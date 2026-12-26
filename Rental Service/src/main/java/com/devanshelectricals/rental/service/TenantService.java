package com.devanshelectricals.rental.service;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.rental.dto.RentalRequests.TenantDocumentRequest;
import com.devanshelectricals.rental.dto.RentalRequests.TenantRequest;
import com.devanshelectricals.rental.dto.RentalResponses.TenantDocumentResponse;
import com.devanshelectricals.rental.dto.RentalResponses.TenantResponse;
import com.devanshelectricals.rental.entity.Tenant;
import com.devanshelectricals.rental.entity.TenantDocument;
import com.devanshelectricals.rental.repository.LeaseRepository;
import com.devanshelectricals.rental.repository.TenantDocumentRepository;
import com.devanshelectricals.rental.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static com.devanshelectricals.rental.service.PropertyService.RUNNING;
import static com.devanshelectricals.rental.service.PropertyService.blankToNull;
import static com.devanshelectricals.rental.service.PropertyService.likePattern;

@Service
@RequiredArgsConstructor
public class TenantService {

    private final TenantRepository tenants;
    private final TenantDocumentRepository documents;
    private final LeaseRepository leases;
    private final LeaseLedger ledger;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PagedResponse<TenantResponse> search(String search, boolean includeInactive, int page, int size) {
        return RentalMapper.paged(tenants.search(likePattern(search), includeInactive, PageRequest.of(page, size)), this::toResponse);
    }

    @Transactional(readOnly = true)
    public TenantResponse get(Long id) {
        return toResponse(tenant(id));
    }

    @Transactional
    public TenantResponse create(TenantRequest req) {
        Tenant t = new Tenant();
        apply(t, req);
        return toResponse(tenants.save(t));
    }

    @Transactional
    public TenantResponse update(Long id, TenantRequest req) {
        Tenant t = tenant(id);
        if (Boolean.FALSE.equals(req.active()) && t.isActive() && leases.existsByTenantIdAndStatusIn(id, RUNNING)) {
            throw new BadRequestException("This tenant has a running lease. Close it before deactivating the tenant.");
        }
        apply(t, req);
        return toResponse(t);
    }

    private void apply(Tenant t, TenantRequest req) {
        t.setName(req.name().trim());
        t.setContactPerson(blankToNull(req.contactPerson()));
        t.setPhone(blankToNull(req.phone()));
        t.setAlternatePhone(blankToNull(req.alternatePhone()));
        t.setEmail(blankToNull(req.email()) == null ? null : req.email().trim().toLowerCase());
        t.setPan(upper(req.pan()));
        t.setGstin(upper(req.gstin()));
        t.setAddress(blankToNull(req.address()));
        t.setNotes(blankToNull(req.notes()));
        if (req.active() != null) t.setActive(req.active());
    }

    private TenantResponse toResponse(Tenant t) {
        int running = (int) leases.findByTenantIdOrderByStartDateDesc(t.getId()).stream()
                .filter(l -> RUNNING.contains(l.getStatus())).count();
        return RentalMapper.tenant(t, running, ledger.tenantOutstanding(t.getId()));
    }

    Tenant tenant(Long id) {
        return tenants.findById(id).orElseThrow(() -> new ResourceNotFoundException("Tenant", "id", id));
    }

    // ───────────────────────────────────────────── documents

    @Transactional(readOnly = true)
    public List<TenantDocumentResponse> documents(Long tenantId) {
        tenant(tenantId);
        LocalDate today = LocalDate.now(clock);
        return documents.findByTenantIdOrderByCreatedAtDesc(tenantId).stream().map(d -> RentalMapper.document(d, today)).toList();
    }

    @Transactional
    public TenantDocumentResponse addDocument(Long tenantId, TenantDocumentRequest req) {
        TenantDocument d = TenantDocument.builder().tenant(tenant(tenantId)).build();
        apply(d, req);
        return RentalMapper.document(documents.save(d), LocalDate.now(clock));
    }

    @Transactional
    public TenantDocumentResponse updateDocument(Long tenantId, Long documentId, TenantDocumentRequest req) {
        TenantDocument d = document(tenantId, documentId);
        apply(d, req);
        return RentalMapper.document(d, LocalDate.now(clock));
    }

    @Transactional
    public void deleteDocument(Long tenantId, Long documentId) {
        documents.delete(document(tenantId, documentId));
    }

    private void apply(TenantDocument d, TenantDocumentRequest req) {
        d.setType(req.type());
        d.setTitle(req.title().trim());
        d.setDocumentNumber(blankToNull(req.documentNumber()));
        d.setLink(blankToNull(req.link()));
        d.setExpiryDate(req.expiryDate());
        d.setVerified(req.verified());
        d.setNotes(blankToNull(req.notes()));
    }

    private TenantDocument document(Long tenantId, Long documentId) {
        return documents.findByIdAndTenantId(documentId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Document", "id", documentId));
    }

    private static String upper(String s) {
        String v = blankToNull(s);
        return v == null ? null : v.toUpperCase();
    }
}
