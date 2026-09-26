package com.olivelover.vela.domain.customer.controller;

import com.olivelover.vela.domain.customer.dto.BlacklistCustomerRequest;
import com.olivelover.vela.domain.customer.dto.CreateCustomerRequest;
import com.olivelover.vela.domain.customer.dto.CustomerResponse;
import com.olivelover.vela.domain.customer.dto.UpdateCustomerRequest;
import com.olivelover.vela.domain.customer.service.CustomerService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;

    @PostMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<CustomerResponse>> create(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody CreateCustomerRequest request
    ) {
        CustomerResponse response = customerService.createCustomer(principal.getShopId(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<CustomerResponse>>> list(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<CustomerResponse> response = customerService.listCustomers(principal.getShopId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PatchMapping("/{customerId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<CustomerResponse>> update(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId,
            @Valid @RequestBody UpdateCustomerRequest request
    ) {
        CustomerResponse response = customerService.updateCustomer(principal.getShopId(), customerId, request);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PatchMapping("/{customerId}/blacklist")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<CustomerResponse>> updateBlacklist(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId,
            @RequestBody BlacklistCustomerRequest request
    ) {
        CustomerResponse response = customerService.updateBlacklist(principal.getShopId(), customerId, request);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{customerId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId
    ) {
        customerService.deleteCustomer(principal.getShopId(), customerId);
        return ResponseEntity.noContent().build();
    }
}
