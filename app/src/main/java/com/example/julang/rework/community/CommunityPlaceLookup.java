package com.example.julang.rework.community;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.AppResult;
import java.util.List;
/** W05 adapter supplies existing canonical PlaceRefs; W06 stores IDs only. Worker calls only. */
public interface CommunityPlaceLookup {
    AppResult<PlaceRef> findById(String id);
    AppResult<List<PlaceRef>> search(String query,int limit);
}
