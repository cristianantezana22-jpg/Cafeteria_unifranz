package com.cafeteria.cafeteria_unifranz.infrastructure.web.controllers;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import com.cafeteria.cafeteria_unifranz.application.dto.AuthenticatedUser;
import com.cafeteria.cafeteria_unifranz.application.dto.InventoryAdjustmentRequest;
import com.cafeteria.cafeteria_unifranz.application.dto.InventoryProductResponse;
import com.cafeteria.cafeteria_unifranz.application.services.InventoryService;
import com.cafeteria.cafeteria_unifranz.application.services.AuditLogService;

@RestController
@RequestMapping("/api/admin/inventory")
@PreAuthorize("hasRole('ADMIN')")
public class InventoryController {

    private final InventoryService inventory;
    private final AuditLogService auditLog;

    public InventoryController(InventoryService inventory, AuditLogService auditLog) {
        this.inventory = inventory;
        this.auditLog = auditLog;
    }

    @PatchMapping("/products/{id}")
    public InventoryProductResponse adjustStock(
            @PathVariable Long id,
            @Valid @RequestBody InventoryAdjustmentRequest request,
            @AuthenticationPrincipal AuthenticatedUser admin) {
        InventoryProductResponse updated = inventory.adjustStock(id, request.stock(), admin.id(), request.reason());
        auditLog.record(admin.email(), "AJUSTAR_INVENTARIO",
                "Stock de " + updated.productName() + " actualizado a " + updated.stock() + ".");
        return updated;
    }
}
