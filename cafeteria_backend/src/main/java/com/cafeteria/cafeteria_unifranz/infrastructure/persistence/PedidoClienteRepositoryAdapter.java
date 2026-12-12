package com.cafeteria.cafeteria_unifranz.infrastructure.persistence;

import java.util.Optional;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Repository;

import com.cafeteria.cafeteria_unifranz.domain.EstadoPedido;
import com.cafeteria.cafeteria_unifranz.domain.NuevoPedido;
import com.cafeteria.cafeteria_unifranz.domain.PedidoClienteEstado;
import com.cafeteria.cafeteria_unifranz.domain.PedidoClienteDetalle;
import com.cafeteria.cafeteria_unifranz.domain.PedidoClienteRepository;
import com.cafeteria.cafeteria_unifranz.domain.PedidoRegistrado;

@Repository
public class PedidoClienteRepositoryAdapter implements PedidoClienteRepository {

    private static final String CLIENTE_MOSTRADOR_EMAIL = "pedidos-mostrador@cafeteria.local";

    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;

    public PedidoClienteRepositoryAdapter(JdbcClient jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public PedidoRegistrado registrar(NuevoPedido pedido) {
        Integer usuarioId = pedido.usuarioId() == null ? clienteMostradorId() : pedido.usuarioId();
        String usuarioEmail = pedido.usuarioEmail() == null ? CLIENTE_MOSTRADOR_EMAIL : pedido.usuarioEmail();
        Integer bloqueId = resolverBloqueId(pedido.bloque());

        Integer id = jdbc.sql("""
                        INSERT INTO pedidos (id, ticket_numero, numero_pedido, usuario_id, bloque_id,
                                             origen_pedido, modalidad_servicio, estado,
                                             monto_total, creado_por, creado_cuando)
                        VALUES (DEFAULT, NULL, NULL, :usuario, :bloque, :origen, :modalidad,
                                'PENDIENTE', :total, :email, CURRENT_TIMESTAMP)
                        RETURNING id
                        """)
                .param("usuario", usuarioId)
                .param("bloque", bloqueId)
                .param("origen", pedido.origen())
                .param("modalidad", pedido.modalidadServicio())
                .param("total", pedido.total())
                .param("email", usuarioEmail)
                .query(Long.class)
                .single()
                .intValue();

        String ticket = generarTicket(pedido, id);
        if (ticket != null) {
            jdbc.sql("""
                            UPDATE pedidos
                            SET ticket_numero = :ticket, numero_pedido = :ticket
                            WHERE id = :id
                            """)
                    .param("ticket", ticket)
                    .param("id", id)
                    .update();
        }

        for (NuevoPedido.Linea linea : pedido.lineas()) {
            Integer detailId = jdbc.sql("""
                            INSERT INTO detalle_pedidos
                                (pedido_id, producto_id, nombre_producto, cantidad, precio_unitario, subtotal)
                            VALUES (:pedido, :producto, :nombre, :cantidad, :precio, :subtotal)
                            RETURNING id
                            """)
                    .param("pedido", id)
                    .param("producto", linea.productoId())
                    .param("nombre", linea.nombre())
                    .param("cantidad", linea.cantidad())
                    .param("precio", linea.precioUnitario())
                    .param("subtotal", linea.subtotal())
                    .query(Integer.class)
                    .single();

            for (NuevoPedido.Opcion option : linea.opciones()) {
                jdbc.sql("""
                                INSERT INTO detalle_pedido_opciones
                                    (detalle_pedido_id, opcion_producto_id, nombre_opcion, precio_adicional)
                                VALUES (:detail, :option, :name, :price)
                                """)
                        .param("detail", detailId)
                        .param("option", option.id())
                        .param("name", option.nombre())
                        .param("price", option.precioAdicional())
                        .update();
            }
        }

        jdbc.sql("""
                        INSERT INTO pagos (pedido_id, metodo_pago, estado_pago, referencia_transaccion, monto)
                        VALUES (:pedido, :metodo, :estado, :referencia, :monto)
                        """)
                .param("pedido", id)
                .param("metodo", pedido.metodoPago())
                .param("estado", "COMPLETADO")
                .param("referencia", pedido.referenciaPago())
                .param("monto", pedido.total())
                .update();
        jdbc.sql("UPDATE pagos SET fecha_pago = CURRENT_TIMESTAMP WHERE pedido_id = :id")
                .param("id", id)
                .update();

        return new PedidoRegistrado(id, ticket);
    }

    private Integer clienteMostradorId() {
        Optional<Integer> existingId = jdbc.sql("""
                        SELECT id FROM usuarios
                        WHERE email = :email AND rol = 'CLIENTE' AND eliminado_cuando IS NULL
                        """)
                .param("email", CLIENTE_MOSTRADOR_EMAIL)
                .query(Integer.class)
                .optional();
        if (existingId.isPresent()) return existingId.get();

        jdbc.sql("""
                        INSERT INTO usuarios (nombre_completo, email, password_hash, rol)
                        VALUES ('Cliente de mostrador', :email, :password, 'CLIENTE')
                        ON CONFLICT (email) DO NOTHING
                        """)
                .param("email", CLIENTE_MOSTRADOR_EMAIL)
                .param("password", passwordEncoder.encode(UUID.randomUUID().toString()))
                .update();

        return jdbc.sql("""
                        SELECT id FROM usuarios
                        WHERE email = :email AND rol = 'CLIENTE' AND eliminado_cuando IS NULL
                        """)
                .param("email", CLIENTE_MOSTRADOR_EMAIL)
                .query(Integer.class)
                .single();
    }

    private Integer resolverBloqueId(String bloque) {
        String nombre = switch (bloque) {
            case "BLOQUE_A" -> "Bloque A";
            case "BLOQUE_B" -> "Bloque B";
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona un bloque válido.");
        };
        return jdbc.sql("SELECT id FROM bloques WHERE nombre = :nombre")
                .param("nombre", nombre)
                .query(Integer.class)
                .optional()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "El bloque seleccionado no existe."));
    }

    @Override
    public Optional<PedidoClienteEstado> estadoDe(Integer pedidoId, Integer usuarioId) {
        return jdbc.sql("""
                        SELECT p.estado, p.ticket_numero, pg.estado_pago
                        FROM pedidos p
                        LEFT JOIN pagos pg ON pg.pedido_id = p.id
                        WHERE p.id = :id AND p.usuario_id = :usuario AND p.eliminado_cuando IS NULL
                        """)
                .param("id", pedidoId)
                .param("usuario", usuarioId)
                .query((rs, rowNum) -> new PedidoClienteEstado(
                        EstadoPedido.valueOf(rs.getString("estado")),
                        rs.getString("ticket_numero"),
                        rs.getString("estado_pago")))
                .optional();
    }

    @Override
    public List<PedidoClienteDetalle> historialDe(Integer usuarioId) {
        return consultarPedidos("p.usuario_id = :usuario", "usuario", usuarioId);
    }

    private List<PedidoClienteDetalle> consultarPedidos(String condicion, String parametro, Object valor) {
        List<FilaHistorial> filas = jdbc.sql("""
                        SELECT p.id, COALESCE(p.ticket_numero, p.numero_pedido, 'CQ' || p.id::text) AS ticket,
                               p.estado, COALESCE(b.nombre, 'Bloque A') AS bloque, p.creado_cuando, p.monto_total,
                               d.id AS detalle_id, d.nombre_producto, d.cantidad, d.precio_unitario, d.subtotal,
                               COALESCE(string_agg(DISTINCT op.nombre_opcion, ', ' ORDER BY op.nombre_opcion), '') AS opciones
                        FROM pedidos p
                        LEFT JOIN bloques b ON b.id = p.bloque_id
                        LEFT JOIN detalle_pedidos d ON d.pedido_id = p.id
                        LEFT JOIN detalle_pedido_opciones op ON op.detalle_pedido_id = d.id
                        WHERE %s AND p.eliminado_cuando IS NULL
                        GROUP BY p.id, b.id, d.id
                        ORDER BY p.creado_cuando DESC, p.id DESC, d.id
                        """.formatted(condicion))
                .param(parametro, valor)
                .query((rs, rowNum) -> {
                    Number detalleId = (Number) rs.getObject("detalle_id");
                    Number cantidad = (Number) rs.getObject("cantidad");
                    return new FilaHistorial(
                            rs.getInt("id"),
                            rs.getString("ticket"),
                            EstadoPedido.valueOf(rs.getString("estado")),
                            rs.getString("bloque"),
                            rs.getTimestamp("creado_cuando").toLocalDateTime(),
                            rs.getBigDecimal("monto_total"),
                            detalleId == null ? null : detalleId.intValue(),
                            rs.getString("nombre_producto"),
                            cantidad == null ? null : cantidad.intValue(),
                            rs.getBigDecimal("precio_unitario"),
                            rs.getBigDecimal("subtotal"),
                            rs.getString("opciones"));
                })
                .list();

        Map<Integer, AcumuladorHistorial> pedidos = new LinkedHashMap<>();
        for (FilaHistorial fila : filas) {
            AcumuladorHistorial pedido = pedidos.computeIfAbsent(fila.id(), id ->
                    new AcumuladorHistorial(
                            fila.id(), fila.ticket(), fila.estado(), fila.bloque(),
                            fila.creadoEn(), fila.total(), new ArrayList<>()));
            if (fila.detalleId() != null) {
                List<String> opciones = fila.opciones().isBlank()
                        ? List.of()
                        : List.of(fila.opciones().split(", "));
                pedido.productos().add(new PedidoClienteDetalle.Producto(
                        fila.nombre(), fila.cantidad(), fila.precioUnitario(), fila.subtotal(), opciones));
            }
        }
        return pedidos.values().stream()
                .map(pedido -> new PedidoClienteDetalle(
                        pedido.id(), pedido.ticket(), pedido.estado(), pedido.bloque(),
                        pedido.creadoEn(), pedido.total(), List.copyOf(pedido.productos())))
                .toList();
    }

    private record FilaHistorial(
            Integer id,
            String ticket,
            EstadoPedido estado,
            String bloque,
            java.time.LocalDateTime creadoEn,
            java.math.BigDecimal total,
            Integer detalleId,
            String nombre,
            Integer cantidad,
            java.math.BigDecimal precioUnitario,
            java.math.BigDecimal subtotal,
            String opciones) {
    }

    private record AcumuladorHistorial(
            Integer id,
            String ticket,
            EstadoPedido estado,
            String bloque,
            java.time.LocalDateTime creadoEn,
            java.math.BigDecimal total,
            List<PedidoClienteDetalle.Producto> productos) {
    }

    private String generarTicket(NuevoPedido pedido, Integer id) {
        String prefijo = "PANTALLA_TACTIL".equals(pedido.origen()) ? "PQ" : "CQ";
        return prefijo + id;
    }
}