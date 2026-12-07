package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.audit.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.audit.entity.AuditLog;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.audit.repository.AuditLogRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.web.PageParams;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void record(String action, String entityType, Object entityId, Map<String, Object> detail) {
        Integer actorId = null;
        String actorUsername = null;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated()) {
            Object principal = auth.getPrincipal();
            if (principal instanceof CustomUserDetails cud) {
                actorId = cud.getUserId();
                actorUsername = cud.getUsername();
            } else if (principal instanceof UserDetails ud) {
                actorUsername = ud.getUsername();
            } else if (auth.getName() != null && !"anonymousUser".equals(auth.getName())) {
                actorUsername = auth.getName();
            }
        }
        recordWithActor(actorId, actorUsername, action, entityType, entityId, detail);
    }

    @Transactional
    public void recordWithActor(Integer actorId,
                                String actorUsername,
                                String action,
                                String entityType,
                                Object entityId,
                                Map<String, Object> detail) {
        AuditLog entry = AuditLog.builder()
                .actorId(actorId)
                .actorUsername(actorUsername)
                .action(action)
                .entityType(entityType)
                .entityId(entityId != null ? String.valueOf(entityId) : null)
                .detail(toJson(detail))
                .ip(resolveClientIp())
                .build();
        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> search(String action,
                                 String entityType,
                                 String actor,
                                 LocalDateTime fromDate,
                                 LocalDateTime toDate,
                                 int page,
                                 int size) {
        return auditLogRepository.search(
                blankToNull(action),
                blankToNull(entityType),
                blankToNull(actor),
                fromDate,
                toDate,
                PageParams.of(page, size));
    }

    @Transactional(readOnly = true)
    public List<String> getDistinctActions() {
        return auditLogRepository.findDistinctActions();
    }

    @Transactional(readOnly = true)
    public List<String> getDistinctEntityTypes() {
        return auditLogRepository.findDistinctEntityTypes();
    }

    private String toJson(Map<String, Object> detail) {
        if (detail == null || detail.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(detail);
        } catch (JsonProcessingException ex) {
            return "{\"error\":\"serialization_failed\"}";
        }
    }

    private String resolveClientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest req = attrs.getRequest();
            String forwarded = req.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                String first = forwarded.split(",")[0].trim();
                return first.length() > 64 ? first.substring(0, 64) : first;
            }
            String remote = req.getRemoteAddr();
            return remote != null && remote.length() > 64 ? remote.substring(0, 64) : remote;
        }
        return null;
    }

    private String blankToNull(String value) {
        return (value != null && !value.isBlank()) ? value.trim() : null;
    }
}
