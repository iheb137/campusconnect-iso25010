package com.campusconnect.backend.service;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusconnect.backend.dto.AdminUserResponse;
import com.campusconnect.backend.dto.PageResponse;
import com.campusconnect.backend.entity.AuditAction;
import com.campusconnect.backend.entity.HelpOffer;
import com.campusconnect.backend.entity.HelpRequest;
import com.campusconnect.backend.entity.OfferStatus;
import com.campusconnect.backend.entity.RequestStatus;
import com.campusconnect.backend.entity.Role;
import com.campusconnect.backend.entity.User;
import com.campusconnect.backend.exception.ConflictException;
import com.campusconnect.backend.exception.ResourceNotFoundException;
import com.campusconnect.backend.repository.HelpOfferRepository;
import com.campusconnect.backend.repository.HelpRequestRepository;
import com.campusconnect.backend.repository.ReportRepository;
import com.campusconnect.backend.repository.UserRepository;

/**
 * Gestion des comptes par l'administrateur : recherche, changement de rôle, activation / désactivation
 * et suppression. La suppression anonymise le compte (RG-14) : l'historique (séances, évaluations, audit)
 * reste cohérent, mais plus aucune donnée personnelle n'est conservée.
 */
@Service
public class AdminUserService {

    private static final int MAX_PAGE_SIZE = 100;

    private final UserRepository userRepository;
    private final HelpRequestRepository helpRequestRepository;
    private final HelpOfferRepository helpOfferRepository;
    private final ReportRepository reportRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public AdminUserService(
            UserRepository userRepository,
            HelpRequestRepository helpRequestRepository,
            HelpOfferRepository helpOfferRepository,
            ReportRepository reportRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService) {
        this.userRepository = userRepository;
        this.helpRequestRepository = helpRequestRepository;
        this.helpOfferRepository = helpOfferRepository;
        this.reportRepository = reportRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> search(String query, Role role, int page, int size) {
        String pattern = "%" + (query == null ? "" : query.trim().toLowerCase(Locale.ROOT)) + "%";
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        return PageResponse.from(userRepository.search(role, pattern, pageable).map(AdminUserResponse::from));
    }

    /** RG-10 : un administrateur ne peut pas modifier son propre rôle (pas de perte accidentelle des droits). */
    @Transactional
    public AdminUserResponse changeRole(Long userId, Role role, Long adminId) {
        if (userId.equals(adminId)) {
            throw new ConflictException("Vous ne pouvez pas modifier votre propre rôle");
        }
        User user = find(userId);
        Role previous = user.getRole();
        if (previous != role) {
            user.setRole(role);
            auditService.record(adminId, AuditAction.USER_ROLE_CHANGED, AuditService.USER, userId,
                    previous + " -> " + role);
        }
        return AdminUserResponse.from(user);
    }

    /** RG-10 : un administrateur ne peut pas désactiver son propre compte. */
    @Transactional
    public AdminUserResponse changeEnabled(Long userId, boolean enabled, Long adminId) {
        if (userId.equals(adminId) && !enabled) {
            throw new ConflictException("Vous ne pouvez pas désactiver votre propre compte");
        }
        User user = find(userId);
        if (user.isEnabled() != enabled) {
            user.setEnabled(enabled);
            auditService.record(adminId, enabled ? AuditAction.USER_ENABLED : AuditAction.USER_DISABLED,
                    AuditService.USER, userId, user.getEmail());
        }
        return AdminUserResponse.from(user);
    }

    /**
     * RG-14 : suppression d'un compte par un administrateur.
     * <ul>
     *   <li>impossible sur son propre compte, ou si le compte a une séance en cours
     *       (demande « aide acceptée » dont il est l'auteur ou l'aidant retenu) ;</li>
     *   <li>ses demandes encore ouvertes sont supprimées (avec leurs propositions et signalements)
     *       et ses propositions en attente sont retirées ;</li>
     *   <li>le compte est anonymisé : la connexion devient impossible et l'adresse email est libérée.</li>
     * </ul>
     */
    @Transactional
    public void delete(Long userId, Long adminId) {
        if (userId.equals(adminId)) {
            throw new ConflictException("Vous ne pouvez pas supprimer votre propre compte");
        }
        User user = find(userId);

        List<HelpRequest> requests = helpRequestRepository.findByAuthorId(userId);
        List<HelpOffer> offers = helpOfferRepository.findByHelperId(userId);
        boolean sessionInProgress = requests.stream().anyMatch(r -> r.getStatus() == RequestStatus.AIDE_ACCEPTEE)
                || offers.stream().anyMatch(o -> o.getStatus() == OfferStatus.ACCEPTEE
                        && o.getRequest().getStatus() == RequestStatus.AIDE_ACCEPTEE);
        if (sessionInProgress) {
            throw new ConflictException("Ce compte a une séance en cours : elle doit être terminée avant la suppression");
        }

        List<HelpOffer> pendingOffers = offers.stream()
                .filter(o -> o.getStatus() == OfferStatus.EN_ATTENTE)
                .toList();
        helpOfferRepository.deleteAll(pendingOffers);

        List<HelpRequest> openRequests = requests.stream()
                .filter(r -> r.getStatus() == RequestStatus.OUVERTE)
                .toList();
        for (HelpRequest request : openRequests) {
            helpOfferRepository.deleteAll(helpOfferRepository.findByRequestId(request.getId()));
            reportRepository.deleteAll(reportRepository.findByRequestId(request.getId()));
            helpRequestRepository.delete(request);
        }

        user.anonymize(passwordEncoder.encode(UUID.randomUUID().toString()));
        auditService.record(adminId, AuditAction.USER_DELETED, AuditService.USER, userId,
                "Compte anonymisé ; " + openRequests.size() + " demande(s) ouverte(s) et "
                        + pendingOffers.size() + " proposition(s) en attente supprimées");
    }

    /** Compte existant et non supprimé. */
    private User find(Long userId) {
        return userRepository.findById(userId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable"));
    }
}
