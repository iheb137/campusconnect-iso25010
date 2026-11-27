package com.campusconnect.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;

import com.campusconnect.backend.entity.User;
import com.campusconnect.backend.support.AbstractApiTest;

/** Suppression d'un compte par l'administrateur, avec anonymisation (RG-14). */
class AccountDeletionTests extends AbstractApiTest {

    private HttpResponse<String> delete(String adminToken, Long userId) throws Exception {
        return send("DELETE", "/api/admin/users/" + userId, adminToken, null);
    }

    @Test
    void deletedAccountIsAnonymizedAndCanNoLongerLogIn() throws Exception {
        String student = registerAndLogin();
        Long studentId = meId(student);
        String email = meEmail(student);
        trackAnonymizedUser(studentId);
        String admin = adminLogin();

        assertThat(delete(admin, studentId).statusCode()).isEqualTo(204);

        User stored = userRepository.findById(studentId).orElseThrow();
        assertThat(stored.isDeleted()).isTrue();
        assertThat(stored.getEmail()).isEqualTo("compte-supprime-" + studentId + "@campusconnect.invalid");
        assertThat(stored.getFullName()).isEqualTo("Compte supprimé");
        assertThat(tryLogin(email).statusCode()).isEqualTo(401);
        assertThat(send("GET", "/api/users/me", student, null).statusCode()).isIn(401, 403);
        assertThat(send("GET", "/api/admin/users?q=" + email, admin, null).body()).contains("\"totalElements\":0");
        assertThat(send("GET", "/api/admin/audit?action=USER_DELETED", admin, null).body()).contains("USER_DELETED");
    }

    @Test
    void openRequestsAndPendingOffersOfTheDeletedAccountAreRemoved() throws Exception {
        String student = registerAndLogin();
        Long studentId = meId(student);
        trackAnonymizedUser(studentId);
        Long ownRequest = createRequest(student, newMarker(), subjectIds(student).get(0), "L1");
        String other = registerAndLogin();
        Long otherRequest = createRequest(other, newMarker(), subjectIds(other).get(0), "L2");
        createOffer(student, otherRequest);

        assertThat(delete(adminLogin(), studentId).statusCode()).isEqualTo(204);

        assertThat(helpRequestRepository.findById(ownRequest)).isEmpty();
        assertThat(send("GET", "/api/requests/" + otherRequest + "/offers", other, null).body()).isEqualTo("[]");
    }

    @Test
    void completedSessionsAndRatingsAreKept() throws Exception {
        String author = registerAndLogin();
        String helper = registerAndLogin();
        Long helperId = meId(helper);
        trackAnonymizedUser(helperId);
        Long requestId = completedRequest(author, helper);

        assertThat(delete(adminLogin(), helperId).statusCode()).isEqualTo(204);

        HttpResponse<String> detail = send("GET", "/api/requests/" + requestId, author, null);
        assertThat(detail.statusCode()).isEqualTo(200);
        assertThat(detail.body()).contains("\"status\":\"TERMINEE\"");
    }

    @Test
    void deletionIsRefusedWhileASessionIsInProgress() throws Exception {
        String author = registerAndLogin();
        String helper = registerAndLogin();
        Long helperId = meId(helper);
        acceptedRequest(author, helper);

        HttpResponse<String> response = delete(adminLogin(), helperId);

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("séance en cours");
        assertThat(userRepository.findById(helperId).orElseThrow().isDeleted()).isFalse();
    }

    @Test
    void adminCannotDeleteOwnAccountAndOnlyAdminsCanDelete() throws Exception {
        String admin = adminLogin();
        String student = registerAndLogin();

        assertThat(delete(admin, meId(admin)).statusCode()).isEqualTo(409);
        assertThat(delete(student, meId(admin)).statusCode()).isEqualTo(403);
        assertThat(delete(moderatorLogin(), meId(student)).statusCode()).isEqualTo(403);
        assertThat(delete(admin, 999999999L).statusCode()).isEqualTo(404);
    }

    @Test
    void anAlreadyDeletedAccountCannotBeDeletedOrModifiedAgain() throws Exception {
        String student = registerAndLogin();
        Long studentId = meId(student);
        trackAnonymizedUser(studentId);
        String admin = adminLogin();
        assertThat(delete(admin, studentId).statusCode()).isEqualTo(204);

        assertThat(delete(admin, studentId).statusCode()).isEqualTo(404);
        assertThat(send("PUT", "/api/admin/users/" + studentId + "/enabled", admin, "{\"enabled\":true}").statusCode())
                .isEqualTo(404);
    }
}
