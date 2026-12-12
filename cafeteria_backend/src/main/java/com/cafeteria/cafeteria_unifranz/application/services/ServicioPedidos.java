package com.cafeteria.cafeteria_unifranz.application.services;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.cafeteria.cafeteria_unifranz.domain.NuevoPedido;
import com.cafeteria.cafeteria_unifranz.domain.PedidoClienteEstado;
import com.cafeteria.cafeteria_unifranz.domain.PedidoClienteDetalle;
import com.cafeteria.cafeteria_unifranz.domain.PedidoClienteRepository;
import com.cafeteria.cafeteria_unifranz.domain.PedidoNoEncontradoException;
import com.cafeteria.cafeteria_unifranz.domain.PedidoRegistrado;
import com.cafeteria.cafeteria_unifranz.domain.UserRole;
import com.cafeteria.cafeteria_unifranz.infrastructure.persistence.ProductEntity;
import com.cafeteria.cafeteria_unifranz.infrastructure.persistence.ProductOptionEntity;
import com.cafeteria.cafeteria_unifranz.infrastructure.persistence.ProductJpaRepository;
import com.cafeteria.cafeteria_unifranz.application.dto.AuthenticatedUser;
import com.cafeteria.cafeteria_unifranz.application.dto.CreateOrderItemRequest;
import com.cafeteria.cafeteria_unifranz.application.dto.CreateOrderRequest;
import com.cafeteria.cafeteria_unifranz.application.dto.OrderItemResponse;
import com.cafeteria.cafeteria_unifranz.application.dto.RespuestaPedido;
import com.cafeteria.cafeteria_unifranz.application.dto.PedidoEstadoResponse;
import com.cafeteria.cafeteria_unifranz.application.dto.RespuestaPedidoCliente;
import com.cafeteria.cafeteria_unifranz.application.services.AuditLogService;

@Service
public class ServicioPedidos {

    private static final Set<String> SERVICE_MODES = Set.of("COMER_AQUI", "LLEVAR");
    private static final Set<String> PAYMENT_METHODS = Set.of("QR");

    private final ProductJpaRepository products;
    private final PedidoClienteRepository pedidos;
    private final NotificadorTiempoReal notificador;
    private final InventoryService inventory;
    private final AuditLogService auditLog;

    public ServicioPedidos(
            ProductJpaRepository products,
            PedidoClienteRepository pedidos,
            NotificadorTiempoReal notificador,
            InventoryService inventory,
            AuditLogService auditLog) {
        this.products = products;
        this.pedidos = pedidos;
        this.notificador = notificador;
        this.inventory = inventory;
        this.auditLog = auditLog;
    }

    private void validateRequiredOptions(
            java.util.Collection<ProductOptionEntity> availableOptions,
            List<ProductOptionEntity> selectedOptions) {
        Map<String, Long> selectedByGroup = selectedOptions.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        ProductOptionEntity::getGroup,
                        java.util.stream.Collectors.counting()));
        for (ProductOptionEntity option : availableOptions) {
            if (option.isRequired() && selectedByGroup.getOrDefault(option.getGroup(), 0L) != 1L) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Selecciona una opción para " + option.getProduct().getName() + ".");
            }
        }
        if (selectedByGroup.values().stream().anyMatch(count -> count > 1)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Selecciona como máximo una opción por grupo.");
        }
    }

    @Transactional
    public RespuestaPedido createOrder(CreateOrderRequest request, AuthenticatedUser user) {
        if (user != null && user.role() != UserRole.CLIENTE && user.role() != UserRole.PANTALLA) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Este rol no puede registrar pedidos de cliente.");
        }
        CheckoutOptions options = validateCheckoutOptions(request);

        Map<LineKey, Integer> quantities = new LinkedHashMap<>();
        for (CreateOrderItemRequest requestedItem : request.items()) {
            if (requestedItem == null || requestedItem.quantity() <= 0) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Cada producto debe tener una cantidad mayor que cero.");
            }
            List<Long> optionIds = requestedItem.optionIds() == null
                    ? List.of()
                    : requestedItem.optionIds().stream().distinct().sorted().toList();
            if (requestedItem.optionIds() != null && optionIds.size() != requestedItem.optionIds().size()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se puede repetir una opción.");
            }
            quantities.merge(
                    new LineKey(parseProductId(requestedItem.productId()), optionIds),
                    requestedItem.quantity(),
                    Integer::sum);
        }

        List<NuevoPedido.Linea> lines = new ArrayList<>();
        Map<Long, Integer> quantitiesByProduct = new HashMap<>();
        for (Map.Entry<LineKey, Integer> entry : quantities.entrySet()) {
            ProductEntity product = products.findById(entry.getKey().productId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "El producto " + entry.getKey().productId() + " ya no está disponible."));
            if (!product.isAvailable()) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Producto agotado: " + product.getName() + ".");
            }
            if ("BLOQUE_B".equals(options.bloque()) && esAlmuerzo(product)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "El Bloque B no ofrece almuerzos.");
            }
            Map<Long, ProductOptionEntity> activeOptions = product.getOptions().stream()
                    .filter(ProductOptionEntity::isActive)
                    .collect(java.util.stream.Collectors.toMap(ProductOptionEntity::getId, option -> option));
            List<ProductOptionEntity> selectedOptions = entry.getKey().optionIds().stream()
                    .map(optionId -> {
                        ProductOptionEntity option = activeOptions.get(optionId);
                        if (option == null) {
                            throw new ResponseStatusException(
                                    HttpStatus.BAD_REQUEST,
                                    "Una de las opciones seleccionadas ya no está disponible.");
                        }
                        return option;
                    })
                    .toList();
            validateRequiredOptions(activeOptions.values(), selectedOptions);
            BigDecimal optionPrice = selectedOptions.stream()
                    .map(ProductOptionEntity::getAdditionalPrice)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            int quantity = entry.getValue();
            lines.add(new NuevoPedido.Linea(
                    product.getId().intValue(),
                    product.getName(),
                    quantity,
                    product.getPrice().add(optionPrice),
                    selectedOptions.stream()
                            .map(option -> new NuevoPedido.Opcion(
                                    option.getId(), option.getName(), option.getAdditionalPrice()))
                            .toList()));
            quantitiesByProduct.merge(product.getId(), quantity, Integer::sum);
        }

        boolean placedAtKiosk = user != null && user.role() == UserRole.PANTALLA;
        String paymentMethod = options.paymentMethod();
        NuevoPedido newOrder = new NuevoPedido(
                user == null ? null : user.id(),
                user == null ? null : user.email(),
                placedAtKiosk ? "PANTALLA_TACTIL" : "WEB_MOVIL",
                options.serviceMode(),
                options.bloque(),
                paymentMethod,
                "QR",
                lines);

        PedidoRegistrado saved = pedidos.registrar(newOrder);
        inventory.decreaseForOrder(saved.id(), user == null ? null : user.id(), quantitiesByProduct);
        notificador.pedidosActualizados(saved.id());
        auditLog.record(user == null ? "ANÓNIMO" : user.email(), "CREAR_PEDIDO",
                "Pedido " + saved.id() + " registrado.");

        List<OrderItemResponse> items = lines.stream()
                .map(line -> new OrderItemResponse(
                        line.productoId().longValue(), line.nombre(), line.precioUnitario(),
                        line.cantidad(), line.subtotal(),
                        line.opciones().stream().map(NuevoPedido.Opcion::nombre).toList()))
                .toList();
        BigDecimal total = newOrder.total();
        return new RespuestaPedido(
                saved.id().longValue(), saved.ticket(),
                user == null ? null : user.id().longValue(),
                options.serviceMode(), paymentMethod, items, total, LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public PedidoEstadoResponse estadoDePedido(Integer pedidoId, AuthenticatedUser user) {
        if (user == null) {
            throw new PedidoNoEncontradoException();
        }
        return pedidos.estadoDe(pedidoId, user.id())
                .map(this::toOrderStatus)
                .orElseThrow(PedidoNoEncontradoException::new);
    }

    @Transactional(readOnly = true)
    public List<RespuestaPedidoCliente> historialDeCliente(AuthenticatedUser user) {
        if (user == null || user.role() != UserRole.CLIENTE) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Inicia sesión para ver tus pedidos.");
        }
        return pedidos.historialDe(user.id()).stream()
                .map(this::crearRespuestaPedidoCliente)
                .toList();
    }

    @Transactional(readOnly = true)
    private RespuestaPedidoCliente crearRespuestaPedidoCliente(PedidoClienteDetalle pedido) {
        return new RespuestaPedidoCliente(
                pedido.id(),
                pedido.ticket(),
                pedido.estado().name(),
                pedido.bloque(),
                pedido.creadoEn(),
                pedido.total(),
                pedido.productos().stream()
                        .map(producto -> new RespuestaPedidoCliente.Producto(
                                producto.nombre(),
                                producto.cantidad(),
                                producto.precioUnitario(),
                                producto.subtotal(),
                                producto.opciones()))
                        .toList());
    }

    private CheckoutOptions validateCheckoutOptions(CreateOrderRequest request) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El pedido es obligatorio.");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El pedido debe incluir al menos un producto.");
        }

        String serviceMode = request.serviceMode() == null ? "COMER_AQUI" : request.serviceMode();
        String paymentMethod = request.paymentMethod() == null ? "QR" : request.paymentMethod();
        String bloque = request.bloque();
        if (!SERVICE_MODES.contains(serviceMode)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La modalidad debe ser COMER_AQUI o LLEVAR.");
        }
        if (!PAYMENT_METHODS.contains(paymentMethod)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El método de pago no es válido.");
        }
        if (!"BLOQUE_A".equals(bloque) && !"BLOQUE_B".equals(bloque)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona un bloque válido.");
        }
        return new CheckoutOptions(serviceMode, paymentMethod, bloque);
    }

    private PedidoEstadoResponse toOrderStatus(PedidoClienteEstado estado) {
        return new PedidoEstadoResponse(estado.estado().name(), estado.ticket(), estado.estadoPago());
    }

    private long parseProductId(String productId) {
        try {
            long id = Long.parseLong(productId);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El identificador de producto no es válido.",
                    exception);
        }
        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "El identificador de producto no es válido.");
    }

    private boolean esAlmuerzo(ProductEntity product) {
        String nombreCategoria = product.getCategory().getName();
        return product.isMenuDelDia()
                || (nombreCategoria != null
                        && nombreCategoria.toLowerCase(java.util.Locale.ROOT).startsWith("almuerzo"));
    }

    private record CheckoutOptions(String serviceMode, String paymentMethod, String bloque) {
    }

    private record LineKey(Long productId, List<Long> optionIds) {
    }
}