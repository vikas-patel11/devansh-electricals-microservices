package com.devanshelectricals.inventory.dto.request;

import jakarta.validation.constraints.Pattern;

/** Shop-side details of a stocked model that the catalog doesn't carry. */
public record ItemDetailsRequest(
        @Pattern(regexp = "^$|^[0-9]{4,8}$", message = "HSN code is 4 to 8 digits") String hsnCode
) {
}
