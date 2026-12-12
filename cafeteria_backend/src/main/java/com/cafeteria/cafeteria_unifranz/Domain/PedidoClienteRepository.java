package com.cafeteria.cafeteria_unifranz.domain;

import java.util.Optional;
import java.util.List;

public interface PedidoClienteRepository {

    PedidoRegistrado registrar(NuevoPedido pedido);

    Optional<PedidoClienteEstado> estadoDe(Integer pedidoId, Integer usuarioId);

    List<PedidoClienteDetalle> historialDe(Integer usuarioId);

}