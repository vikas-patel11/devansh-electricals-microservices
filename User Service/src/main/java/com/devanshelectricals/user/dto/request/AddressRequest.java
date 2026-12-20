package com.devanshelectricals.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AddressRequest {

    @Size(max = 40)
    private String label;

    @NotBlank(message = "Recipient name is required")
    @Size(max = 120)
    private String recipientName;

    @NotBlank(message = "Phone is required")
    @Pattern(regexp = "^[6-9]\\d{9}$", message = "Phone must be a valid 10-digit Indian number")
    private String phone;

    @NotBlank(message = "Address line 1 is required")
    @Size(max = 200)
    private String line1;

    @Size(max = 200)
    private String line2;

    @NotBlank(message = "City is required")
    private String city;

    @NotBlank(message = "State is required")
    private String state;

    @NotBlank(message = "Pincode is required")
    @Pattern(regexp = "^\\d{6}$", message = "Pincode must be a 6-digit Indian PIN code")
    private String pincode;

    private String country;

    private boolean makeDefault;
}
