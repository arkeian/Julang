package com.example.julang.rework.mascot;

import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.shell.ReworkDeepLink;
import com.example.julang.rework.shell.ReworkTab;

/**
 * Single AI conversation bridge ensuring the floating companion opens the exact same AI session/route
 * as the center AI tab without duplicating conversation history ([L019], [W07 seam]).
 */
public final class CompanionAiSessionBridge {

    public interface AiTabNavigator {
        void openAiDestination(ReworkDeepLink deepLink, String optionalPromptSeed);
    }

    private PlaceRef activePlaceContext;
    private String lastConversationSessionId;

    public synchronized void setActivePlaceContext(PlaceRef place) {
        this.activePlaceContext = place;
    }

    public synchronized PlaceRef getActivePlaceContext() {
        return activePlaceContext;
    }

    public synchronized void bindSharedAiSessionId(String sessionId) {
        this.lastConversationSessionId = sessionId;
    }

    public synchronized String getSharedAiSessionId() {
        return lastConversationSessionId;
    }

    public synchronized ReworkDeepLink buildTargetDeepLink() {
        if (activePlaceContext != null) {
            return ReworkDeepLink.toPlace(ReworkTab.AI, activePlaceContext.getPlaceId());
        }
        return ReworkDeepLink.parse("julang://ai");
    }

    public void launchSharedAi(AiTabNavigator navigator, String optionalPromptSeed) {
        if (navigator != null) {
            navigator.openAiDestination(buildTargetDeepLink(), optionalPromptSeed);
        }
    }
}
