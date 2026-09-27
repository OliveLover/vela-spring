package com.olivelover.vela.domain.customer.service;

import com.olivelover.vela.domain.customer.dto.BlacklistCustomerRequest;
import com.olivelover.vela.domain.customer.dto.CreateCustomerRequest;
import com.olivelover.vela.domain.customer.dto.CustomerResponse;
import com.olivelover.vela.domain.customer.dto.UpdateCustomerRequest;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final ShopRepository shopRepository;

    public CustomerResponse createCustomer(UUID shopId, CreateCustomerRequest request) {
        if (customerRepository.existsByShopIdAndPhone(shopId, request.phone())) {
            throw new BusinessException(ErrorCode.CUSTOMER_PHONE_DUPLICATED);
        }

        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));

        Customer customer = Customer.builder()
                .shop(shop)
                .name(request.name())
                .phone(request.phone())
                .memo(request.memo())
                .birthDate(request.birthDate())
                .gender(request.gender())
                .build();
        customerRepository.save(customer);

        return CustomerResponse.from(customer);
    }

    @Transactional(readOnly = true)
    public List<CustomerResponse> listCustomers(UUID shopId) {
        return customerRepository.findByShopIdAndIsActiveTrue(shopId).stream()
                .map(CustomerResponse::from)
                .toList();
    }

    public CustomerResponse updateCustomer(UUID shopId, UUID customerId, UpdateCustomerRequest request) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));

        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        boolean phoneChanged = !customer.getPhone().equals(request.phone());
        if (phoneChanged && customerRepository.existsByShopIdAndPhone(shopId, request.phone())) {
            throw new BusinessException(ErrorCode.CUSTOMER_PHONE_DUPLICATED);
        }

        customer.updateProfile(request.name(), request.phone(), request.memo(), request.birthDate(), request.gender());

        return CustomerResponse.from(customer);
    }

    public CustomerResponse updateBlacklist(UUID shopId, UUID customerId, BlacklistCustomerRequest request) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));

        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        if (request.isBlacklisted()) {
            customer.blacklist(request.reason());
        } else {
            customer.unblacklist();
        }

        return CustomerResponse.from(customer);
    }

    public void deleteCustomer(UUID shopId, UUID customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));

        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        customer.deactivate();
    }
}
