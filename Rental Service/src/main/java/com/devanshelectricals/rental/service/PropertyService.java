package com.devanshelectricals.rental.service;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.rental.dto.RentalRequests.PropertyRequest;
import com.devanshelectricals.rental.dto.RentalRequests.UnitRequest;
import com.devanshelectricals.rental.dto.RentalRequests.ElectricityHistoryRequest;
import com.devanshelectricals.rental.dto.RentalResponses.PropertyResponse;
import com.devanshelectricals.rental.dto.RentalResponses.UnitResponse;
import com.devanshelectricals.rental.dto.RentalResponses.ElectricityHistoryItemResponse;
import com.devanshelectricals.rental.dto.RentalResponses.ElectricityHistoryResponse;
import com.devanshelectricals.rental.dto.RentalResponses.ElectricityBillResponse;
import com.devanshelectricals.rental.entity.ElectricityBill;
import com.devanshelectricals.rental.entity.ElectricityHistoryEntry;
import com.devanshelectricals.rental.entity.Lease;
import com.devanshelectricals.rental.entity.RentalProperty;
import com.devanshelectricals.rental.entity.RentalUnit;
import com.devanshelectricals.rental.enums.LeaseStatus;
import com.devanshelectricals.rental.enums.UnitStatus;
import com.devanshelectricals.rental.repository.LeaseRepository;
import com.devanshelectricals.rental.repository.RentalPropertyRepository;
import com.devanshelectricals.rental.repository.RentalUnitRepository;
import com.devanshelectricals.rental.repository.ElectricityBillRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PropertyService {

    static final Set<LeaseStatus> RUNNING = EnumSet.of(LeaseStatus.ACTIVE, LeaseStatus.NOTICE);

    private final RentalPropertyRepository properties;
    private final RentalUnitRepository units;
    private final LeaseRepository leases;
    private final ElectricityBillRepository electricityBills;

    // ───────────────────────────────────────────── properties

    @Transactional(readOnly = true)
    public List<PropertyResponse> listProperties() {
        List<RentalUnit> allUnits = units.findAllWithProperty();
        Map<Long, Long> unitCount = allUnits.stream().filter(RentalUnit::isActive)
                .filter(u -> u.getStatus() != UnitStatus.OWNER_OCCUPIED)
                .collect(Collectors.groupingBy(u -> u.getProperty().getId(), Collectors.counting()));
        Map<Long, Long> occupied = allUnits.stream()
                .filter(u -> u.isActive() && (u.getStatus() == UnitStatus.OCCUPIED || u.getStatus() == UnitStatus.NOTICE_PERIOD))
                .collect(Collectors.groupingBy(u -> u.getProperty().getId(), Collectors.counting()));
        return properties.findAllByOrderByActiveDescNameAsc().stream()
                .map(p -> RentalMapper.property(p, unitCount.getOrDefault(p.getId(), 0L), occupied.getOrDefault(p.getId(), 0L)))
                .toList();
    }

    @Transactional
    public PropertyResponse createProperty(PropertyRequest req) {
        String name = req.name().trim();
        if (properties.existsByNameIgnoreCase(name)) {
            throw new ConflictException("A property named '" + name + "' already exists");
        }
        RentalProperty p = new RentalProperty();
        apply(p, req);
        return RentalMapper.property(properties.save(p), 0, 0);
    }

    @Transactional
    public PropertyResponse updateProperty(Long id, PropertyRequest req) {
        RentalProperty p = property(id);
        String name = req.name().trim();
        if (properties.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new ConflictException("A property named '" + name + "' already exists");
        }
        if (Boolean.FALSE.equals(req.active()) && p.isActive()) {
            ensureNoRunningLeaseInProperty(id);
        }
        apply(p, req);
        return listProperties().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
    }

    private void apply(RentalProperty p, PropertyRequest req) {
        p.setName(req.name().trim());
        p.setCategory(req.category());
        p.setAddressLine1(blankToNull(req.addressLine1()));
        p.setAddressLine2(blankToNull(req.addressLine2()));
        p.setCity(blankToNull(req.city()));
        p.setState(blankToNull(req.state()));
        p.setPincode(blankToNull(req.pincode()));
        p.setNotes(blankToNull(req.notes()));
        if (req.active() != null) p.setActive(req.active());
    }

    private void ensureNoRunningLeaseInProperty(Long propertyId) {
        boolean running = units.findAllWithProperty().stream()
                .filter(u -> u.getProperty().getId().equals(propertyId))
                .anyMatch(u -> leases.existsByUnitIdAndStatusIn(u.getId(), RUNNING));
        if (running) {
            throw new BadRequestException("This property has units with running leases. Close those leases first.");
        }
    }

    RentalProperty property(Long id) {
        return properties.findById(id).orElseThrow(() -> new ResourceNotFoundException("Property", "id", id));
    }

    // ───────────────────────────────────────────── units

    @Transactional(readOnly = true)
    public List<UnitResponse> listUnits(Long propertyId, UnitStatus status, String search, boolean includeInactive) {
        List<RentalUnit> found = units.search(propertyId, status, includeInactive, likePattern(search));
        Map<Long, Lease> current = runningLeaseByUnit();
        return found.stream().map(u -> RentalMapper.unit(u, current.get(u.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public UnitResponse getUnit(Long id) {
        RentalUnit u = unit(id);
        return RentalMapper.unit(u, runningLeaseByUnit().get(id));
    }

    @Transactional(readOnly = true)
    public ElectricityHistoryResponse electricityHistory(Long unitId) {
        return electricityHistoryResponse(unit(unitId));
    }

    @Transactional
    public ElectricityHistoryResponse updateElectricityHistory(Long unitId, ElectricityHistoryRequest req) {
        RentalUnit u = unit(unitId);
        if (!u.getVersion().equals(req.version())) {
            throw new ConflictException("Unit changed since this history was opened. Reload and try again.");
        }
        List<ElectricityBill> existing = electricityBills.findAllByUnitId(unitId);
        if (!Boolean.TRUE.equals(req.billUploads()) && !existing.isEmpty()) {
            throw new ConflictException("Update the app before editing history with attached bills.");
        }
        Map<UUID, ElectricityBill> byId = existing.stream().collect(Collectors.toMap(ElectricityBill::getId, Function.identity()));
        Set<UUID> kept = new HashSet<>();
        Set<UUID> entryIds = new HashSet<>();
        List<ElectricityBill> added = new ArrayList<>();
        List<ElectricityHistoryEntry> history = new ArrayList<>();
        long totalBytes = 0;
        int count = 0;
        for (var entry : req.entries()) {
            UUID entryId = entry.entryId() == null ? UUID.randomUUID() : entry.entryId();
            if (!entryIds.add(entryId)) throw new BadRequestException("Each history entry must have a unique ID");
            if (Boolean.TRUE.equals(req.billUploads()) && entry.bills() == null) {
                throw new BadRequestException("Bill list is required for every history entry");
            }
            if (entry.bills() != null) {
                for (var input : entry.bills()) {
                    if (++count > 100) throw new BadRequestException("A unit can have at most 100 electricity bills");
                    ElectricityBill bill;
                    if (input.id() != null) {
                        bill = byId.get(input.id());
                        if (bill == null || !bill.getEntryId().equals(entryId) || !kept.add(input.id())) {
                            throw new BadRequestException("An attached bill does not belong to this history entry");
                        }
                    } else {
                        bill = newBill(unitId, entryId, input);
                        added.add(bill);
                    }
                    totalBytes += bill.getContent().length;
                    if (totalBytes > 25L * 1024 * 1024) throw new BadRequestException("Total bills for a unit cannot exceed 25 MB");
                }
            }
            history.add(new ElectricityHistoryEntry(entry.accountNumber().trim(), blankToNull(entry.previousName()),
                    blankToNull(entry.newName()), entry.changedOn(), blankToNull(entry.provider()), entryId));
        }
        electricityBills.deleteAll(existing.stream().filter(b -> !kept.contains(b.getId())).toList());
        electricityBills.saveAll(added);
        u.getElectricityHistory().clear();
        u.getElectricityHistory().addAll(history);
        u.setElectricityHistoryRevision(u.getElectricityHistoryRevision() + 1);
        units.saveAndFlush(u);
        return electricityHistoryResponse(u);
    }

    private ElectricityHistoryResponse electricityHistoryResponse(RentalUnit u) {
        Map<UUID, List<ElectricityBillResponse>> bills = electricityBills.findAllByUnitId(u.getId()).stream()
                .collect(Collectors.groupingBy(ElectricityBill::getEntryId, Collectors.mapping(
                        bill -> new ElectricityBillResponse(bill.getId(), bill.getFileName(), bill.getContentType(), bill.getContent().length),
                        Collectors.toList())));
        return new ElectricityHistoryResponse(u.getVersion(), u.getElectricityHistory().stream()
                .map(entry -> new ElectricityHistoryItemResponse(entry.getAccountNumber(), entry.getPreviousName(),
                        entry.getNewName(), entry.getChangedOn(), entry.getProvider(), entry.getEntryId(),
                        entry.getEntryId() == null ? List.of() : bills.getOrDefault(entry.getEntryId(), List.of())))
                .toList(), true);
    }

    @Transactional(readOnly = true)
    public byte[] electricityBill(Long unitId, UUID billId) {
        return electricityBills.findByIdAndUnitId(billId, unitId)
                .orElseThrow(() -> new ResourceNotFoundException("Electricity bill", "id", billId)).getContent();
    }

    private ElectricityBill newBill(Long unitId, UUID entryId, com.devanshelectricals.rental.dto.RentalRequests.ElectricityBillInput input) {
        String name = blankToNull(input.fileName());
        String type = input.contentType();
        if (name == null || name.length() > 160 || name.chars().anyMatch(Character::isISOControl)
                || name.contains("/") || name.contains("\\") || input.data() == null || input.data().length() > 6990508) {
            throw new BadRequestException("Each bill needs a valid file name and content");
        }
        byte[] content;
        try {
            content = Base64.getDecoder().decode(input.data());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid bill data");
        }
        if (content.length == 0 || content.length > 5 * 1024 * 1024 || !validBillType(name, type, content)) {
            throw new BadRequestException("Each bill must be a PDF, JPG, PNG or WebP file up to 5 MB");
        }
        return new ElectricityBill(UUID.randomUUID(), unitId, entryId, name, type, content);
    }

    private boolean validBillType(String name, String type, byte[] bytes) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if ("application/pdf".equals(type) && lower.endsWith(".pdf"))
            return bytes.length >= 5 && new String(bytes, 0, 5, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-");
        if ("image/jpeg".equals(type) && (lower.endsWith(".jpg") || lower.endsWith(".jpeg")))
            return bytes.length >= 3 && (bytes[0] & 255) == 255 && (bytes[1] & 255) == 216 && (bytes[2] & 255) == 255;
        if ("image/png".equals(type) && lower.endsWith(".png"))
            return bytes.length >= 8 && java.util.Arrays.equals(java.util.Arrays.copyOf(bytes, 8),
                    new byte[]{(byte) 137, 80, 78, 71, 13, 10, 26, 10});
        if ("image/webp".equals(type) && lower.endsWith(".webp"))
            return bytes.length >= 12 && new String(bytes, 0, 4, java.nio.charset.StandardCharsets.US_ASCII).equals("RIFF")
                    && new String(bytes, 8, 4, java.nio.charset.StandardCharsets.US_ASCII).equals("WEBP");
        return false;
    }
    @Transactional
    public UnitResponse createUnit(UnitRequest req) {
        RentalProperty p = property(req.propertyId());
        if (!p.isActive()) {
            throw new BadRequestException("Property '" + p.getName() + "' is inactive");
        }
        String number = req.unitNumber().trim();
        if (units.existsByPropertyIdAndUnitNumberIgnoreCase(p.getId(), number)) {
            throw new ConflictException("Unit " + number + " already exists in " + p.getName());
        }
        RentalUnit u = RentalUnit.builder().property(p).build();
        apply(u, req);
        applyOwnerOccupied(u, req.ownerOccupied());
        return RentalMapper.unit(units.save(u), null);
    }

    @Transactional
    public UnitResponse updateUnit(Long id, UnitRequest req) {
        RentalUnit u = unit(id);
        RentalProperty p = u.getProperty();
        if (!p.getId().equals(req.propertyId())) {
            if (leases.existsByUnitIdAndStatusIn(id, RUNNING)) {
                throw new BadRequestException("A unit with a running lease can't be moved to another property");
            }
            p = property(req.propertyId());
            u.setProperty(p);
        }
        String number = req.unitNumber().trim();
        if (units.existsByPropertyIdAndUnitNumberIgnoreCaseAndIdNot(p.getId(), number, id)) {
            throw new ConflictException("Unit " + number + " already exists in " + p.getName());
        }
        if (Boolean.FALSE.equals(req.active()) && u.isActive() && leases.existsByUnitIdAndStatusIn(id, RUNNING)) {
            throw new BadRequestException("This unit has a running lease. Close it before deactivating the unit.");
        }
        applyOwnerOccupied(u, req.ownerOccupied());
        apply(u, req);
        return RentalMapper.unit(u, runningLeaseByUnit().get(id));
    }

    /** Owner can switch non-leased units between vacant, maintenance and owner use. */
    @Transactional
    public UnitResponse setUnitStatus(Long id, UnitStatus status) {
        RentalUnit u = unit(id);
        if (status != UnitStatus.VACANT && status != UnitStatus.MAINTENANCE && status != UnitStatus.OWNER_OCCUPIED) {
            throw new BadRequestException("Occupied / notice status is set by the unit's lease");
        }
        if (leases.existsByUnitIdAndStatusIn(id, RUNNING)) {
            throw new BadRequestException("This unit has a running lease");
        }
        u.setStatus(status);
        return RentalMapper.unit(u, null);
    }

    private void applyOwnerOccupied(RentalUnit u, Boolean ownerOccupied) {
        if (ownerOccupied == null || ownerOccupied == (u.getStatus() == UnitStatus.OWNER_OCCUPIED)) return;
        if (u.getId() != null && leases.existsByUnitIdAndStatusIn(u.getId(), RUNNING)) {
            throw new BadRequestException("This unit has a running lease");
        }
        u.setStatus(ownerOccupied ? UnitStatus.OWNER_OCCUPIED : UnitStatus.VACANT);
    }

    private void apply(RentalUnit u, UnitRequest req) {
        u.setUnitNumber(req.unitNumber().trim());
        u.setUnitType(req.unitType());
        u.setFloor(blankToNull(req.floor()));
        u.setAreaSqFt(req.areaSqFt());
        u.setExpectedRent(req.expectedRent());
        u.setNotes(blankToNull(req.notes()));
        if (req.active() != null) u.setActive(req.active());
    }

    RentalUnit unit(Long id) {
        return units.findById(id).orElseThrow(() -> new ResourceNotFoundException("Unit", "id", id));
    }

    private Map<Long, Lease> runningLeaseByUnit() {
        return leases.findByStatusIn(RUNNING).stream()
                .collect(Collectors.toMap(l -> l.getUnit().getId(), Function.identity(), (a, b) -> a));
    }

    // ───────────────────────────────────────────── helpers

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    static String likePattern(String search) {
        String s = blankToNull(search);
        return s == null ? null : "%" + s.toLowerCase() + "%";
    }
}
