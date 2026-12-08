package com.example.julang.rework.mascot;

import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.WeatherSnapshot;

import java.util.Locale;

/**
 * Contextual, calm Indonesian companion snippets tied strictly to app state without streak guilt
 * or network polling spam ([C016], [L014], [L015], [WTH012]).
 */
public final class CompanionSnippetCatalog {

    public static final class ContextualSnippet {
        public final String snippetId;
        public final String messageIndonesian;
        public final MascotEvent mascotEvent;

        public ContextualSnippet(String snippetId, String messageIndonesian, MascotEvent mascotEvent) {
            this.snippetId = snippetId;
            this.messageIndonesian = messageIndonesian;
            this.mascotEvent = mascotEvent;
        }
    }

    private CompanionSnippetCatalog() {
    }

    public static ContextualSnippet forContext(
            PlaceRef focusedPlace,
            WeatherSnapshot weather,
            boolean offline) {
        if (offline) {
            String msg = "Mode luring aktif—katalog budaya tersimpan tetap siap dijelajahi.";
            return new ContextualSnippet(
                    "offline_ready",
                    msg,
                    new MascotEvent(MascotEvent.Type.OFFLINE, 60, MascotEvent.InterruptPolicy.PREEMPT_IF_HIGHER, false, msg));
        }

        if (weather != null && weather.getKind() == WeatherSnapshot.Kind.WARNING) {
            String msg = "Ada peringatan cuaca resmi di " + weather.getAreaLabel()
                    + ". Periksa detail cuaca sebelum berangkat.";
            return new ContextualSnippet(
                    "weather_warning_" + weather.getAreaLabel().toLowerCase(Locale.ROOT),
                    msg,
                    new MascotEvent(MascotEvent.Type.WEATHER_CAUTION, 75, MascotEvent.InterruptPolicy.PREEMPT_IF_HIGHER, false, msg));
        }

        if (weather != null && weather.getRainProbabilityPercent() != null
                && weather.getRainProbabilityPercent() >= 65) {
            String msg = "Peluang hujan tinggi di sekitar " + weather.getAreaLabel()
                    + ". Siapkan jas hujan bila keluar ruangan.";
            return new ContextualSnippet(
                    "weather_rain_" + weather.getAreaLabel().toLowerCase(Locale.ROOT),
                    msg,
                    new MascotEvent(MascotEvent.Type.WEATHER_CAUTION, 55, MascotEvent.InterruptPolicy.PREEMPT_IF_HIGHER, false, null));
        }

        if (focusedPlace != null) {
            String msg = "Ingin tahu sejarah singkat " + focusedPlace.getDisplayName()
                    + "? Ketuk Julang untuk bertanya.";
            return new ContextualSnippet(
                    "place_tip_" + focusedPlace.getPlaceId(),
                    msg,
                    new MascotEvent(MascotEvent.Type.SPEAK, 45, MascotEvent.InterruptPolicy.DROP_IF_BUSY, false, null));
        }

        String msg = "Siap jelajah budaya Nusantara hari ini? Ketuk untuk buka asisten AI.";
        return new ContextualSnippet(
                "welcome_default",
                msg,
                new MascotEvent(MascotEvent.Type.WELCOME, 30, MascotEvent.InterruptPolicy.DROP_IF_BUSY, false, null));
    }
}
