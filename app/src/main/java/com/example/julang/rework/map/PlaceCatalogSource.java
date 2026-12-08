package com.example.julang.rework.map;

import com.example.julang.rework.core.contracts.PlaceRef;

import java.util.List;

/**
 * Canonical PlaceRef catalog source abstraction avoiding duplicate persistent place directories ([MAP011]).
 */
public interface PlaceCatalogSource {

    List<PlaceRef> listAll();

    default PlaceRef findById(String placeId) {
        if (placeId == null) {
            return null;
        }
        for (PlaceRef ref : listAll()) {
            if (placeId.equals(ref.getPlaceId())) {
                return ref;
            }
        }
        return null;
    }
}
