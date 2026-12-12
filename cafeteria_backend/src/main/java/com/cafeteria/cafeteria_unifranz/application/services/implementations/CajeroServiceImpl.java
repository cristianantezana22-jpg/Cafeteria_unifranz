package com.cafeteria.cafeteria_unifranz.application.services.implementations;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cafeteria.cafeteria_unifranz.domain.BloqueCaja;
import com.cafeteria.cafeteria_unifranz.domain.CajeroSinBloqueException;
import com.cafeteria.cafeteria_unifranz.domain.EstadoPedido;
import com.cafeteria.cafeteria_unifranz.domain.PedidoAlmuerzoRestringidoException;
import com.cafeteria.cafeteria_unifranz.domain.PedidoCaja;
import com.cafeteria.cafeteria_unifranz.domain.PedidoCajaRepository;
import com.cafeteria.cafeteria_unifranz.domain.PedidoNoEncontradoException;
import com.cafeteria.cafeteria_unifranz.domain.TransicionEstadoInvalidaException;
import com.cafeteria.cafeteria_unifranz.application.dto.AuthenticatedUser;
import com.cafeteria.cafeteria_unifranz.application.dto.CajeroPerfilResponse;
import com.cafeteria.cafeteria_unifranz.application.dto.PedidoCajaResponse;
import com.cafeteria.cafeteria_unifranz.application.services.CajeroService;
import com.cafeteria.cafeteria_unifranz.application.services.NotificadorTiempoReal;
import com.cafeteria.cafeteria_unifranz.application.services.AuditLogService;

@Service
public class CajeroServiceImpl implements CajeroService {

    private final PedidoCajaRepository pedidoRepository;
    private final NotificadorTiempoReal notificador;
    private final AuditLogService auditLog;

    public CajeroServiceImpl(
            PedidoCajaRepository pedidoRepository,
            NotificadorTiempoReal notificador,
            AuditLogService auditLog) {
    this.pedidoRepository = pedidoRepository;
    this.notificador = notificador;
    this.auditLog = auditLog;
    }

    @Override
    public CajeroPerfilResponse perfil(AuthenticatedUser cajero) {
        BloqueCaja bloque = resolverBloque(cajero);
        return new CajeroPerfilResponse(bloque.etiqueta(), bloque.gestionaAlmuerzos());
    }

    @Override
    public List<PedidoCajaResponse> listarPedidos(AuthenticatedUser cajero) {
        BloqueCaja bloque = resolverBloque(cajero);
        return pedidoRepository.listarVigentes().stream()
                .map(pedido -> toResponse(pedido, bloque))
                .toList();
    }

    @Override
    @Transactional
    public PedidoCajaResponse actualizarEstado(AuthenticatedUser cajero, Integer pedidoId, EstadoPedido nuevoEstado) {
        BloqueCaja bloque = resolverBloque(cajero);
        PedidoCaja pedido = pedidoRepository.buscarPorId(pedidoId)
                .orElseThrow(PedidoNoEncontradoException::new);

        if (!bloque.puedeGestionar(pedido)) {
            throw new PedidoAlmuerzoRestringidoException(bloque.etiqueta());
        }
        if (!permiteTransicion(pedido, nuevoEstado)) {
            throw new TransicionEstadoInvalidaException(pedido.estado(), nuevoEstado);
        }

        pedidoRepository.cambiarEstado(pedido.id(), pedido.estado(), nuevoEstado, cajero.id(), cajero.email());
        auditLog.record(cajero.email(), "ACTUALIZAR_PEDIDO",
                "Pedido " + pedidoId + " cambió a " + nuevoEstado.name() + ".");
        notificador.pedidosActualizados(pedidoId);

        PedidoCaja actualizado = pedidoRepository.buscarPorId(pedidoId)
                .orElseThrow(PedidoNoEncontradoException::new);
        return toResponse(actualizado, bloque);
    }

    private BloqueCaja resolverBloque(AuthenticatedUser cajero) {
        return pedidoRepository.bloqueDeCajero(cajero.id())
                .flatMap(BloqueCaja::deId)
                .orElseThrow(CajeroSinBloqueException::new);
    }

    private boolean permiteTransicion(PedidoCaja pedido, EstadoPedido nuevoEstado) {
        return pedido.estado().puedeTransicionarA(nuevoEstado);
    }

    private String siguienteEstadoPara(PedidoCaja pedido) {
        return pedido.estado().siguiente().map(EstadoPedido::name).orElse(null);
    }

    private PedidoCajaResponse toResponse(PedidoCaja pedido, BloqueCaja bloque) {
        return new PedidoCajaResponse(
                pedido.id(),
                pedido.ticket(),
                pedido.estado().name(),
                pedido.origen(),
                pedido.cliente(),
                pedido.metodoPago(),
                pedido.estadoPago(),
                pedido.total(),
                pedido.creadoEn(),
                pedido.almuerzo(),
                bloque.puedeGestionar(pedido),
                siguienteEstadoPara(pedido),
                pedido.estado().puedeCancelarse(),
                pedido.items().stream()
                        .map(item -> new PedidoCajaResponse.Item(item.nombre(), item.cantidad(), item.subtotal()))
                        .toList());
    }
}
