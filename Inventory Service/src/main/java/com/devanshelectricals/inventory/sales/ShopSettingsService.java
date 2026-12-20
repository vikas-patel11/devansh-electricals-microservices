package com.devanshelectricals.inventory.sales;

import com.devanshelectricals.inventory.dto.ShopSettingsDto;
import com.devanshelectricals.inventory.entity.ShopSettings;
import com.devanshelectricals.inventory.repository.ShopSettingsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The shop's invoice details (single row). */
@Service
@RequiredArgsConstructor
@Transactional
public class ShopSettingsService {

    public static final String DEFAULT_INVOICE_PREFIX = "INV";
    public static final String DEFAULT_CREDIT_NOTE_PREFIX = "CN";
    public static final String DEFAULT_NON_GST_PREFIX = "BILL";

    private final ShopSettingsRepository repo;

    @Transactional(readOnly = true)
    public ShopSettings current() {
        return repo.findById(ShopSettings.SINGLETON_ID).orElseGet(() -> ShopSettings.builder().id(ShopSettings.SINGLETON_ID).build());
    }

    @Transactional(readOnly = true)
    public ShopSettingsDto get() {
        return dto(current());
    }

    public ShopSettingsDto update(ShopSettingsDto d) {
        ShopSettings s = current();
        s.setLegalName(blank(d.legalName()));
        s.setTradeName(blank(d.tradeName()));
        s.setGstin(d.gstin() == null || d.gstin().isBlank() ? null : d.gstin().trim().toUpperCase());
        s.setAddressLine1(blank(d.addressLine1()));
        s.setAddressLine2(blank(d.addressLine2()));
        s.setCity(blank(d.city()));
        s.setState(blank(d.state()));
        // The GSTIN's first two digits are the state code; use them when the code is left empty.
        s.setStateCode(blank(d.stateCode()) != null ? d.stateCode().trim() : s.getGstin() != null ? s.getGstin().substring(0, 2) : null);
        s.setPincode(blank(d.pincode()));
        s.setPhone(blank(d.phone()));
        s.setEmail(blank(d.email()));
        s.setInvoicePrefix(blank(d.invoicePrefix()));
        s.setCreditNotePrefix(blank(d.creditNotePrefix()));
        s.setNonGstPrefix(blank(d.nonGstPrefix()));
        s.setBankName(blank(d.bankName()));
        s.setBankAccountNumber(blank(d.bankAccountNumber()));
        s.setBankIfsc(blank(d.bankIfsc()));
        s.setUpiId(blank(d.upiId()));
        s.setInvoiceTerms(blank(d.invoiceTerms()));
        return dto(repo.save(s));
    }

    public String invoicePrefix() {
        String p = current().getInvoicePrefix();
        return p != null ? p : DEFAULT_INVOICE_PREFIX;
    }

    public String nonGstPrefix() {
        String p = current().getNonGstPrefix();
        return p != null ? p : DEFAULT_NON_GST_PREFIX;
    }

    public String creditNotePrefix() {
        String p = current().getCreditNotePrefix();
        return p != null ? p : DEFAULT_CREDIT_NOTE_PREFIX;
    }

    private static ShopSettingsDto dto(ShopSettings s) {
        return new ShopSettingsDto(s.getLegalName(), s.getTradeName(), s.getGstin(), s.getAddressLine1(), s.getAddressLine2(),
                s.getCity(), s.getState(), s.getStateCode(), s.getPincode(), s.getPhone(), s.getEmail(),
                s.getInvoicePrefix() != null ? s.getInvoicePrefix() : DEFAULT_INVOICE_PREFIX,
                s.getCreditNotePrefix() != null ? s.getCreditNotePrefix() : DEFAULT_CREDIT_NOTE_PREFIX,
                s.getBankName(), s.getBankAccountNumber(), s.getBankIfsc(), s.getUpiId(), s.getInvoiceTerms(),
                s.getGstin() != null && s.getStateCode() != null,
                s.getNonGstPrefix() != null ? s.getNonGstPrefix() : DEFAULT_NON_GST_PREFIX);
    }

    private static String blank(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
