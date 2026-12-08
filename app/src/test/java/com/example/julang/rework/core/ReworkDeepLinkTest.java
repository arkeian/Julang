package com.example.julang.rework.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import com.example.julang.rework.shell.ReworkDeepLink;
import com.example.julang.rework.shell.ReworkTab;

import org.junit.Test;

public class ReworkDeepLinkTest {

    @Test
    public void parsesTabPlaceAndTargetRoundTrip() {
        ReworkDeepLink link = ReworkDeepLink.toTarget(ReworkTab.COMMUNITY, "borobudur", "thread_01");
        assertEquals("julang://community/borobudur/thread_01", link.toUriString());

        ReworkDeepLink parsed = ReworkDeepLink.parse(link.toUriString());
        assertEquals(ReworkTab.COMMUNITY, parsed.getTab());
        assertEquals("borobudur", parsed.getPlaceId());
        assertEquals("thread_01", parsed.getTargetId());

        ReworkDeepLink rootTab = ReworkDeepLink.parse("julang://settings");
        assertEquals(ReworkTab.SETTINGS, rootTab.getTab());
        assertNull(rootTab.getPlaceId());
        assertNull(rootTab.getTargetId());
    }

    @Test
    public void rejectsBadSchemesTraversalAndUnknownTabs() {
        String[] badUris = {
                "https://julang.app/map/borobudur",
                "javascript:alert(1)",
                "julang://unknown/borobudur",
                "julang://map/../secret",
                "julang://map/BadId",
                "julang://map/borobudur/thread_01/extra",
                "julang://community//thread_01",
                "julang://community/borobudur/",
                "julang://map/borobudur?x=1",
                "julang://map/borobudur#frag",
                "julang://user@map/borobudur",
                "julang://map:8080/borobudur"
        };
        for (String uri : badUris) {
            try {
                ReworkDeepLink.parse(uri);
                fail("Expected IllegalArgumentException for " + uri);
            } catch (IllegalArgumentException expected) {
                // expected
            }
        }
    }
}
