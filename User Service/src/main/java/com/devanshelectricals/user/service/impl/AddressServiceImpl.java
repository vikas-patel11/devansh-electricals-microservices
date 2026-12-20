package com.devanshelectricals.user.service.impl;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.user.dto.request.AddressRequest;
import com.devanshelectricals.user.dto.response.AddressResponse;
import com.devanshelectricals.user.entity.Address;
import com.devanshelectricals.user.entity.User;
import com.devanshelectricals.user.repository.AddressRepository;
import com.devanshelectricals.user.repository.UserRepository;
import com.devanshelectricals.user.service.AddressService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AddressServiceImpl implements AddressService {

    private static final int MAX_ADDRESSES_PER_USER = 20;

    private final AddressRepository addresses;
    private final UserRepository users;

    @Override
    @Transactional(readOnly = true)
    public List<AddressResponse> list(String ownerEmail) {
        Long userId = userId(ownerEmail);
        return addresses.findByUserIdOrderByIsDefaultDescCreatedAtDesc(userId).stream()
                .map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AddressResponse get(String ownerEmail, Long addressId) {
        return toResponse(owned(ownerEmail, addressId));
    }

    @Override
    public AddressResponse create(String ownerEmail, AddressRequest request) {
        Long userId = userId(ownerEmail);
        if (addresses.countByUserId(userId) >= MAX_ADDRESSES_PER_USER) {
            throw new BadRequestException("Maximum of " + MAX_ADDRESSES_PER_USER + " saved addresses reached");
        }
        boolean isFirstAddress = addresses.countByUserId(userId) == 0;
        boolean makeDefault = request.isMakeDefault() || isFirstAddress;

        if (makeDefault) {
            clearExistingDefault(userId);
        }

        Address saved = addresses.save(Address.builder()
                .userId(userId)
                .label(request.getLabel())
                .recipientName(request.getRecipientName())
                .phone(request.getPhone())
                .line1(request.getLine1())
                .line2(request.getLine2())
                .city(request.getCity())
                .state(request.getState())
                .pincode(request.getPincode())
                .country(request.getCountry() == null || request.getCountry().isBlank() ? "India" : request.getCountry())
                .isDefault(makeDefault)
                .build());
        log.info("Address created: id={}, userId={}", saved.getId(), userId);
        return toResponse(saved);
    }

    @Override
    public AddressResponse update(String ownerEmail, Long addressId, AddressRequest request) {
        Address address = owned(ownerEmail, addressId);
        address.setLabel(request.getLabel());
        address.setRecipientName(request.getRecipientName());
        address.setPhone(request.getPhone());
        address.setLine1(request.getLine1());
        address.setLine2(request.getLine2());
        address.setCity(request.getCity());
        address.setState(request.getState());
        address.setPincode(request.getPincode());
        if (request.getCountry() != null && !request.getCountry().isBlank()) {
            address.setCountry(request.getCountry());
        }
        if (request.isMakeDefault() && !address.isDefault()) {
            clearExistingDefault(address.getUserId());
            address.setDefault(true);
        }
        log.info("Address updated: id={}", addressId);
        return toResponse(address);
    }

    @Override
    public void delete(String ownerEmail, Long addressId) {
        Address address = owned(ownerEmail, addressId);
        boolean wasDefault = address.isDefault();
        Long userId = address.getUserId();
        addresses.delete(address);

        // Promote the most recently added remaining address to default so the
        // customer always has one default address once at least one exists.
        if (wasDefault) {
            addresses.findByUserIdOrderByIsDefaultDescCreatedAtDesc(userId).stream()
                    .findFirst()
                    .ifPresent(next -> {
                        next.setDefault(true);
                        addresses.save(next);
                    });
        }
        log.info("Address deleted: id={}", addressId);
    }

    @Override
    public AddressResponse setDefault(String ownerEmail, Long addressId) {
        Address address = owned(ownerEmail, addressId);
        clearExistingDefault(address.getUserId());
        address.setDefault(true);
        log.info("Address set as default: id={}", addressId);
        return toResponse(address);
    }

    // ───────────────────────────────────────────────────────────────── helpers

    private void clearExistingDefault(Long userId) {
        addresses.findByUserIdAndIsDefaultTrue(userId).ifPresent(current -> {
            current.setDefault(false);
            addresses.save(current);
        });
    }

    private Long userId(String email) {
        User user = users.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        return user.getId();
    }

    private Address owned(String ownerEmail, Long addressId) {
        Long userId = userId(ownerEmail);
        return addresses.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", "id", addressId));
    }

    private AddressResponse toResponse(Address a) {
        return AddressResponse.builder()
                .id(a.getId())
                .label(a.getLabel())
                .recipientName(a.getRecipientName())
                .phone(a.getPhone())
                .line1(a.getLine1())
                .line2(a.getLine2())
                .city(a.getCity())
                .state(a.getState())
                .pincode(a.getPincode())
                .country(a.getCountry())
                .isDefault(a.isDefault())
                .build();
    }
}
