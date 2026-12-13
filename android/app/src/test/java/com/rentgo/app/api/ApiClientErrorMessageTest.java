package com.rentgo.app.api;

import com.rentgo.app.local.LocalCall;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ApiClientErrorMessageTest {
    @Test
    public void localFailureMessageIsShownInsteadOfGenericError() {
        assertEquals("Identifiants incorrects.",
                ApiClient.errorMessage(new LocalCall.LocalException("Identifiants incorrects.")));
        assertEquals("Accès administrateur refusé.",
                ApiClient.errorMessage(new LocalCall.LocalException("Accès administrateur refusé.")));
    }

    @Test
    public void unknownFailureStillFallsBackToGenericError() {
        assertEquals("Une erreur est survenue. Veuillez réessayer.",
                ApiClient.errorMessage(new RuntimeException()));
    }
}
