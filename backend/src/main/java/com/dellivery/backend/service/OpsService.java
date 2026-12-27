package com.dellivery.backend.service;

import com.dellivery.backend.business.AddressPincodeValidationService;
import com.dellivery.backend.dto.request.UpdateBrandRequest;
import com.dellivery.backend.dto.response.BrandResponse;
import com.dellivery.backend.dto.response.ConversationResponse;
import com.dellivery.backend.dto.response.OpsConversationSummary;
import com.dellivery.backend.dto.response.OpsMetricsResponse;
import com.dellivery.backend.dto.response.OpsNdrSummary;
import com.dellivery.backend.dto.response.PageResponse;
import com.dellivery.backend.dto.response.PincodeValidationResult;
import com.dellivery.backend.dto.response.ShipmentDetailResponse;
import com.dellivery.backend.dto.response.WritebackDetailResponse;
import com.dellivery.backend.entity.Brand;
import com.dellivery.backend.entity.Conversation;
import com.dellivery.backend.entity.Message;
import com.dellivery.backend.entity.NdrEvent;
import com.dellivery.backend.entity.Shipment;
import com.dellivery.backend.entity.WritebackOperation;
import com.dellivery.backend.repository.BrandRepository;
import com.dellivery.backend.repository.ConversationRepository;
import com.dellivery.backend.repository.MessageRepository;
import com.dellivery.backend.repository.NdrRepository;
import com.dellivery.backend.repository.ShipmentRepository;
import com.dellivery.backend.repository.WritebackRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class OpsService {

    private static final Set<String> RESCUE_ACTIONS = Set.of(
            "SCHEDULE_REATTEMPT",
            "UPDATE_ADDRESS",
            "SWITCH_TO_PREPAID"
    );

    private static final Set<String> ALLOWED_TONES = Set.of(
            "friendly",
            "formal",
            "concise"
    );

    private static final double RTO_SAVINGS_MIDPOINT_INR = 175.0;
    // Estimated unit cost per contacted NDR (chat + lightweight LLM inference).
    private static final double ESTIMATED_COST_PER_CONTACT_INR = 1.85;

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final NdrRepository ndrRepository;
    private final ShipmentRepository shipmentRepository;
    private final WritebackRepository writebackRepository;
    private final BrandRepository brandRepository;
    private final AddressPincodeValidationService pincodeValidationService;

    public OpsService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            NdrRepository ndrRepository,
            ShipmentRepository shipmentRepository,
            WritebackRepository writebackRepository,
            BrandRepository brandRepository,
            AddressPincodeValidationService pincodeValidationService
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.ndrRepository = ndrRepository;
        this.shipmentRepository = shipmentRepository;
        this.writebackRepository = writebackRepository;
        this.brandRepository = brandRepository;
        this.pincodeValidationService = pincodeValidationService;
    }

    @Transactional(readOnly = true)
    public PageResponse<OpsConversationSummary> listConversations(
            String status,
            String ownerType,
            String reasonCode,
            String language,
            String brand,
            String search,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 200);

        List<Conversation> conversations =
                conversationRepository.findAllWithShipmentAndBrandOrderByUpdatedAtDesc();
        Map<UUID, NdrEvent> latestNdrByShipment = buildLatestNdrMap();
        Map<UUID, WritebackOperation> latestWritebackByShipment = buildLatestWritebackMap();
        Map<UUID, List<Message>> messagesByConversation = buildMessagesByConversationMap();

        String normStatus = norm(status);
        String normOwner = norm(ownerType);
        String normReason = norm(reasonCode);
        String normLang = norm(language);
        String normBrand = norm(brand);
        String normSearch = norm(search);

        List<OpsConversationSummary> filtered = new ArrayList<>();

        for (Conversation c : conversations) {
            Shipment s = c.getShipment();
            NdrEvent ndr = latestNdrByShipment.get(s.getId());
            WritebackOperation wb = latestWritebackByShipment.get(s.getId());
            List<Message> msgs = messagesByConversation.getOrDefault(c.getId(), List.of());
            Message lastMsg = msgs.isEmpty() ? null : msgs.get(msgs.size() - 1);

            String brandName = s.getBrand() != null ? s.getBrand().getName() : null;
            String ndrReason = ndr != null ? ndr.getReasonCode() : null;
            String effectiveLang = c.getLanguage() != null ? c.getLanguage() : s.getPreferredLanguage();

            if (normStatus != null && !normStatus.equals(norm(c.getStatus()))) continue;
            if (normOwner != null && !normOwner.equals(norm(c.getOwnerType()))) continue;
            if (normReason != null && !normReason.equals(norm(ndrReason))) continue;
            if (normLang != null && !normLang.equals(norm(effectiveLang))) continue;
            if (normBrand != null && !normBrand.equals(norm(brandName))) continue;
            if (normSearch != null && !matchesSearch(
                    normSearch,
                    s.getAwb(),
                    s.getCustomerName(),
                    brandName,
                    s.getCity(),
                    s.getPincode(),
                    ndrReason
            )) continue;

            filtered.add(new OpsConversationSummary(
                    c.getId(),
                    s.getAwb(),
                    brandName,
                    s.getCustomerName(),
                    maskPhone(s.getCustomerPhone()),
                    s.getCity(),
                    s.getPincode(),
                    ndrReason,
                    ndr != null ? ndr.getCourierRemark() : null,
                    ndr != null ? ndr.getAttemptNo() : null,
                    s.getPaymentMode(),
                    s.getCodAmount(),
                    s.getShipmentStatus(),
                    effectiveLang,
                    c.getStatus(),
                    c.getOwnerType(),
                    c.isReminderSent(),
                    s.isCustomerOptedOut(),
                    msgs.size(),
                    lastMsg != null ? lastMsg.getSender() : null,
                    lastMsg != null ? truncate(lastMsg.getContent(), 120) : null,
                    lastMsg != null ? lastMsg.getCreatedAt() : c.getUpdatedAt(),
                    wb != null ? wb.getOperationType() : null,
                    wb != null ? wb.getStatus() : null,
                    c.getStartedAt(),
                    c.getResolvedAt()
            ));
        }

        return paginate(filtered, safePage, safeSize);
    }

    @Transactional(readOnly = true)
    public PageResponse<OpsNdrSummary> listNdrs(
            String sourceStatus,
            String processingStatus,
            String reasonCode,
            String brand,
            String language,
            Boolean hasConversation,
            String search,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 200);

        List<NdrEvent> ndrs = ndrRepository.findAllWithShipmentAndBrandOrderByAttemptedAtDesc();
        Map<UUID, Conversation> latestConvByShipment = buildLatestConversationMap();

        String normSource = norm(sourceStatus);
        String normProcessing = norm(processingStatus);
        String normReason = norm(reasonCode);
        String normBrand = norm(brand);
        String normLang = norm(language);
        String normSearch = norm(search);

        List<OpsNdrSummary> filtered = new ArrayList<>();

        for (NdrEvent ndr : ndrs) {
            Shipment s = ndr.getShipment();
            Conversation conv = latestConvByShipment.get(s.getId());
            String brandName = s.getBrand() != null ? s.getBrand().getName() : null;
            String lang = s.getPreferredLanguage();

            if (normSource != null && !normSource.equals(norm(ndr.getSourceStatus()))) continue;
            if (normProcessing != null && !normProcessing.equals(norm(ndr.getProcessingStatus()))) continue;
            if (normReason != null && !normReason.equals(norm(ndr.getReasonCode()))) continue;
            if (normBrand != null && !normBrand.equals(norm(brandName))) continue;
            if (normLang != null) {
                if ("unknown".equals(normLang)) {
                    if (lang != null && !lang.isBlank()) continue;
                } else if (!normLang.equals(norm(lang))) {
                    continue;
                }
            }
            if (hasConversation != null && (conv != null) != hasConversation) continue;
            if (normSearch != null && !matchesSearch(
                    normSearch,
                    s.getAwb(),
                    ndr.getTmsNdrId(),
                    s.getCustomerName(),
                    brandName,
                    s.getCity(),
                    s.getPincode(),
                    ndr.getReasonCode()
            )) continue;

            filtered.add(new OpsNdrSummary(
                    ndr.getId(),
                    ndr.getTmsNdrId(),
                    s.getAwb(),
                    brandName,
                    s.getCustomerName(),
                    maskPhone(s.getCustomerPhone()),
                    s.getCity(),
                    s.getPincode(),
                    ndr.getReasonCode(),
                    ndr.getCourierRemark(),
                    ndr.getAttemptNo(),
                    ndr.getAttemptedAt(),
                    ndr.getSourceStatus(),
                    ndr.getProcessingStatus(),
                    lang,
                    s.getPaymentMode(),
                    s.getCodAmount(),
                    s.getShipmentStatus(),
                    s.isCustomerOptedOut(),
                    conv != null ? conv.getId() : null,
                    conv != null ? conv.getStatus() : null,
                    conv != null ? conv.getOwnerType() : null
            ));
        }

        return paginate(filtered, safePage, safeSize);
    }

    @Transactional(readOnly = true)
    public OpsMetricsResponse getMetrics() {
        List<NdrEvent> ndrs = ndrRepository.findAllWithShipmentAndBrandOrderByAttemptedAtDesc();
        List<Conversation> conversations =
                conversationRepository.findAllWithShipmentAndBrandOrderByUpdatedAtDesc();
        List<WritebackOperation> writebacks =
                writebackRepository.findAllWithShipmentOrderByUpdatedAtDesc();

        long totalNdrs = ndrs.size();
        long openNdrs = ndrs.stream()
                .filter(n -> "open".equalsIgnoreCase(n.getSourceStatus()))
                .count();
        long totalShipments = shipmentRepository.count();

        long contacted = conversations.stream()
                .map(c -> c.getShipment().getId())
                .distinct()
                .count();
        long activeConversations = conversations.stream()
                .filter(c -> "ACTIVE".equalsIgnoreCase(c.getStatus()))
                .count();
        long resolvedConversations = conversations.stream()
                .filter(c -> "RESOLVED".equalsIgnoreCase(c.getStatus()))
                .count();
        long humanTakeoverCount = conversations.stream()
                .filter(c -> "HUMAN".equalsIgnoreCase(c.getOwnerType()))
                .count();
        long reminderSentCount = conversations.stream()
                .filter(Conversation::isReminderSent)
                .count();
        long optedOutCount = shipmentRepository.findAll().stream()
                .filter(Shipment::isCustomerOptedOut)
                .count();

        Map<UUID, String> successfulOutcomeByShipment = new HashMap<>();
        long failedWritebacks = 0;

        for (WritebackOperation wb : writebacks) {
            if ("FAILED".equalsIgnoreCase(wb.getStatus())) {
                failedWritebacks++;
            } else if ("SUCCEEDED".equalsIgnoreCase(wb.getStatus())) {
                // writebacks sorted newest first, keep latest succeeded action per shipment
                successfulOutcomeByShipment.putIfAbsent(
                        wb.getShipment().getId(),
                        wb.getOperationType()
                );
            }
        }

        long rescuedCount = successfulOutcomeByShipment.values().stream()
                .filter(RESCUE_ACTIONS::contains)
                .count();
        long rtoCount = successfulOutcomeByShipment.values().stream()
                .filter("CONFIRM_RTO"::equals)
                .count();

        Map<String, Long> byOutcome = new LinkedHashMap<>();
        for (String action : successfulOutcomeByShipment.values()) {
            byOutcome.merge(action, 1L, Long::sum);
        }

        Map<String, Long> byReasonCode = new LinkedHashMap<>();
        Map<String, Long> byBrand = new LinkedHashMap<>();
        for (NdrEvent n : ndrs) {
            byReasonCode.merge(
                    n.getReasonCode() != null ? n.getReasonCode() : "UNKNOWN",
                    1L,
                    Long::sum
            );
            String bName = n.getShipment().getBrand() != null
                    ? n.getShipment().getBrand().getName()
                    : "Unassigned";
            byBrand.merge(bName, 1L, Long::sum);
        }

        Map<String, Long> byLanguage = new LinkedHashMap<>();
        for (Conversation c : conversations) {
            String lang = c.getLanguage() != null ? c.getLanguage()
                    : c.getShipment().getPreferredLanguage();
            String key = (lang == null || lang.isBlank()) ? "en" : lang.toLowerCase(Locale.ROOT);
            byLanguage.merge(key, 1L, Long::sum);
        }

        List<Double> resolveMinutes = conversations.stream()
                .filter(c -> c.getStartedAt() != null && c.getResolvedAt() != null)
                .map(c -> Duration.between(c.getStartedAt(), c.getResolvedAt()).toSeconds() / 60.0)
                .filter(m -> m >= 0)
                .sorted()
                .toList();

        Double medianMinutes = resolveMinutes.isEmpty() ? null : computeMedian(resolveMinutes);
        Double avgMinutes = resolveMinutes.isEmpty() ? null
                : round2(resolveMinutes.stream().mapToDouble(Double::doubleValue).average().orElse(0));

        double contactRate = totalShipments == 0 ? 0.0 : round2((contacted * 100.0) / totalShipments);
        double resolutionRate = conversations.isEmpty() ? 0.0
                : round2((resolvedConversations * 100.0) / conversations.size());
        double rescuedPercent = contacted == 0 ? 0.0 : round2((rescuedCount * 100.0) / contacted);

        double estimatedSavings = round2(rescuedCount * RTO_SAVINGS_MIDPOINT_INR);
        double costPerRescued = rescuedCount == 0 ? 0.0
                : round2((contacted * ESTIMATED_COST_PER_CONTACT_INR) / rescuedCount);

        return new OpsMetricsResponse(
                totalNdrs,
                openNdrs,
                totalShipments,
                contacted,
                activeConversations,
                resolvedConversations,
                humanTakeoverCount,
                optedOutCount,
                reminderSentCount,
                rescuedCount,
                rtoCount,
                failedWritebacks,
                contactRate,
                resolutionRate,
                rescuedPercent,
                medianMinutes,
                avgMinutes,
                estimatedSavings,
                costPerRescued,
                RTO_SAVINGS_MIDPOINT_INR,
                byReasonCode,
                byLanguage,
                sortByValueDesc(byBrand),
                byOutcome
        );
    }

    @Transactional(readOnly = true)
    public ShipmentDetailResponse getShipmentDetail(String awb) {
        if (awb == null || awb.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "AWB is required");
        }

        Shipment shipment = shipmentRepository.findByAwb(awb.trim())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Shipment not found"
                ));

        NdrEvent latestNdr = ndrRepository
                .findFirstByShipment_IdOrderByCreatedAtDesc(shipment.getId())
                .orElse(null);

        Conversation latestConv = conversationRepository
                .findFirstByShipment_IdOrderByStartedAtDesc(shipment.getId())
                .orElse(null);

        List<WritebackDetailResponse> writebacks = writebackRepository
                .findAllByShipment_IdOrderByCreatedAtDesc(shipment.getId())
                .stream()
                .map(w -> toWritebackDetail(w, shipment.getAwb()))
                .toList();

        ConversationResponse convResponse = latestConv == null ? null : new ConversationResponse(
                latestConv.getId(),
                shipment.getAwb(),
                latestConv.getLanguage(),
                latestConv.getStatus(),
                latestConv.getOwnerType(),
                latestConv.isReminderSent(),
                shipment.isCustomerOptedOut(),
                latestConv.getStartedAt(),
                latestConv.getResolvedAt()
        );

        Brand brand = shipment.getBrand();

        return new ShipmentDetailResponse(
                shipment.getId(),
                shipment.getAwb(),
                brand != null ? brand.getName() : null,
                brand != null ? brand.getTone() : null,
                shipment.getCustomerName(),
                maskPhone(shipment.getCustomerPhone()),
                shipment.getPreferredLanguage(),
                shipment.getAddressLine1(),
                shipment.getLandmark(),
                shipment.getCity(),
                shipment.getPincode(),
                shipment.getPaymentMode(),
                shipment.getCodAmount(),
                shipment.getShipmentStatus(),
                shipment.isCustomerOptedOut(),
                latestNdr != null ? latestNdr.getId() : null,
                latestNdr != null ? latestNdr.getTmsNdrId() : null,
                latestNdr != null ? latestNdr.getReasonCode() : null,
                latestNdr != null ? latestNdr.getCourierRemark() : null,
                latestNdr != null ? latestNdr.getAttemptNo() : null,
                latestNdr != null ? latestNdr.getAttemptedAt() : null,
                latestNdr != null ? latestNdr.getSourceStatus() : null,
                convResponse,
                writebacks
        );
    }

    @Transactional(readOnly = true)
    public List<WritebackDetailResponse> getWritebacks(String awb) {
        Shipment shipment = shipmentRepository.findByAwb(awb.trim())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Shipment not found"
                ));

        return writebackRepository
                .findAllByShipment_IdOrderByCreatedAtDesc(shipment.getId())
                .stream()
                .map(w -> toWritebackDetail(w, shipment.getAwb()))
                .toList();
    }

    public PincodeValidationResult checkPincode(String pincode) {
        return pincodeValidationService.validate(pincode);
    }

    @Transactional(readOnly = true)
    public List<BrandResponse> listBrands() {
        List<Brand> brands = brandRepository.findAll();
        List<NdrEvent> ndrs = ndrRepository.findAllWithShipmentAndBrandOrderByAttemptedAtDesc();
        List<Conversation> convs =
                conversationRepository.findAllWithShipmentAndBrandOrderByUpdatedAtDesc();
        List<WritebackOperation> writebacks =
                writebackRepository.findAllWithShipmentOrderByUpdatedAtDesc();

        Map<UUID, Long> ndrCounts = new HashMap<>();
        for (NdrEvent n : ndrs) {
            if (n.getShipment().getBrand() != null) {
                ndrCounts.merge(n.getShipment().getBrand().getId(), 1L, Long::sum);
            }
        }

        Map<UUID, Long> convCounts = new HashMap<>();
        for (Conversation c : convs) {
            if (c.getShipment().getBrand() != null) {
                convCounts.merge(c.getShipment().getBrand().getId(), 1L, Long::sum);
            }
        }

        Map<UUID, String> rescuedShipments = new HashMap<>();
        Map<UUID, UUID> shipmentToBrand = new HashMap<>();
        for (WritebackOperation wb : writebacks) {
            if ("SUCCEEDED".equalsIgnoreCase(wb.getStatus())
                    && RESCUE_ACTIONS.contains(wb.getOperationType())
                    && wb.getShipment().getBrand() != null) {
                rescuedShipments.putIfAbsent(wb.getShipment().getId(), wb.getOperationType());
                shipmentToBrand.put(wb.getShipment().getId(), wb.getShipment().getBrand().getId());
            }
        }

        Map<UUID, Long> rescuedCounts = new HashMap<>();
        for (UUID shipmentId : rescuedShipments.keySet()) {
            UUID bId = shipmentToBrand.get(shipmentId);
            if (bId != null) {
                rescuedCounts.merge(bId, 1L, Long::sum);
            }
        }

        return brands.stream()
                .sorted(Comparator.comparing(Brand::getName, String.CASE_INSENSITIVE_ORDER))
                .map(b -> new BrandResponse(
                        b.getId(),
                        b.getName(),
                        b.getTone(),
                        b.isActive(),
                        ndrCounts.getOrDefault(b.getId(), 0L),
                        convCounts.getOrDefault(b.getId(), 0L),
                        rescuedCounts.getOrDefault(b.getId(), 0L)
                ))
                .toList();
    }

    @Transactional
    public BrandResponse updateBrand(UUID brandId, UpdateBrandRequest request) {
        Brand brand = brandRepository.findById(brandId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Brand not found"
                ));

        if (request != null && request.tone() != null && !request.tone().isBlank()) {
            String tone = request.tone().trim().toLowerCase(Locale.ROOT);
            if (!ALLOWED_TONES.contains(tone)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Tone must be one of: friendly, formal, concise"
                );
            }
            brand.setTone(tone);
        }

        if (request != null && request.active() != null) {
            brand.setActive(request.active());
        }

        brandRepository.save(brand);

        return listBrands().stream()
                .filter(b -> b.id().equals(brandId))
                .findFirst()
                .orElse(new BrandResponse(
                        brand.getId(), brand.getName(), brand.getTone(), brand.isActive(), 0, 0, 0
                ));
    }

    // ---- helpers ----

    private Map<UUID, NdrEvent> buildLatestNdrMap() {
        Map<UUID, NdrEvent> map = new HashMap<>();
        for (NdrEvent n : ndrRepository.findAllWithShipmentAndBrandOrderByAttemptedAtDesc()) {
            map.putIfAbsent(n.getShipment().getId(), n);
        }
        return map;
    }

    private Map<UUID, Conversation> buildLatestConversationMap() {
        Map<UUID, Conversation> map = new HashMap<>();
        for (Conversation c : conversationRepository.findAllWithShipmentAndBrandOrderByUpdatedAtDesc()) {
            map.putIfAbsent(c.getShipment().getId(), c);
        }
        return map;
    }

    private Map<UUID, WritebackOperation> buildLatestWritebackMap() {
        Map<UUID, WritebackOperation> map = new HashMap<>();
        for (WritebackOperation w : writebackRepository.findAllWithShipmentOrderByUpdatedAtDesc()) {
            map.putIfAbsent(w.getShipment().getId(), w);
        }
        return map;
    }

    private Map<UUID, List<Message>> buildMessagesByConversationMap() {
        Map<UUID, List<Message>> map = new HashMap<>();
        for (Message m : messageRepository.findAllWithConversationOrderByCreatedAtAsc()) {
            map.computeIfAbsent(m.getConversation().getId(), ignored -> new ArrayList<>())
                    .add(m);
        }
        return map;
    }

    private WritebackDetailResponse toWritebackDetail(WritebackOperation w, String awb) {
        return new WritebackDetailResponse(
                w.getId(),
                awb,
                w.getOperationType(),
                w.getStatus(),
                w.getIdempotencyKey(),
                w.getAttemptCount(),
                w.getRequestPayload(),
                w.getLastError(),
                w.getNextRetryAt(),
                w.getCreatedAt(),
                w.getUpdatedAt()
        );
    }

    private <T> PageResponse<T> paginate(List<T> items, int page, int size) {
        long total = items.size();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        int from = page * size;
        if (from >= items.size()) {
            return new PageResponse<>(Collections.emptyList(), page, size, total, totalPages);
        }
        int to = Math.min(from + size, items.size());
        return new PageResponse<>(items.subList(from, to), page, size, total, totalPages);
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) return null;
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() <= 4) return "****";
        return "X".repeat(digits.length() - 4) + digits.substring(digits.length() - 4);
    }

    private String truncate(String value, int maxLen) {
        if (value == null) return null;
        return value.length() <= maxLen ? value : value.substring(0, maxLen - 1) + "…";
    }

    private String norm(String value) {
        if (value == null || value.isBlank() || "all".equalsIgnoreCase(value.trim())) {
            return null;
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private boolean matchesSearch(String needle, String... fields) {
        for (String field : fields) {
            if (field != null && field.toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private double computeMedian(List<Double> sorted) {
        int n = sorted.size();
        if (n % 2 == 1) {
            return round2(sorted.get(n / 2));
        }
        return round2((sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0);
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private Map<String, Long> sortByValueDesc(Map<String, Long> source) {
        Map<String, Long> result = new LinkedHashMap<>();
        source.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .forEach(e -> result.put(e.getKey(), e.getValue()));
        return result;
    }
}
