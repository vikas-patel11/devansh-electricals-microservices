package com.devanshelectricals.user.service;

import com.devanshelectricals.user.dto.request.AddressRequest;
import com.devanshelectricals.user.dto.response.AddressResponse;

import java.util.List;

public interface AddressService {

    List<AddressResponse> list(String ownerEmail);

    AddressResponse get(String ownerEmail, Long addressId);

    AddressResponse create(String ownerEmail, AddressRequest request);

    AddressResponse update(String ownerEmail, Long addressId, AddressRequest request);

    void delete(String ownerEmail, Long addressId);

    AddressResponse setDefault(String ownerEmail, Long addressId);
}
