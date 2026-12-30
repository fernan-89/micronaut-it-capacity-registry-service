package com.thinklab.infrastructure.adapter.out.persistence.repository;

import com.mongodb.client.model.IndexModel;
import com.thinklab.kit.data.DeclaredIndexes;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Which indexes the service asks the kit for. That MongoDB creates and obeys them is proved in the integration suite. */
class DeclaredIndexesTest {

    private static List<String> names(DeclaredIndexes declared, Predicate<IndexModel> which) {
        return declared.indexes().stream().filter(which).map(index -> index.getOptions().getName()).toList();
    }

    @Test
    @DisplayName("capacity policy: every index keeps the name it has in the databases that already exist")
    void capacityPolicyIndexes() {
        CapacityPolicyIndexes declared = new CapacityPolicyIndexes();

        assertEquals(CapacityPolicyMongoRepositoryAdapter.COLLECTION_NAME, declared.collection());
        assertEquals(List.of("organisationId_1_name_1"), names(declared, index -> true));
        assertEquals(List.of("organisationId_1_name_1"), names(declared, index -> index.getOptions().isUnique()));
    }

    @Test
    @DisplayName("capacity sample: every index keeps the name it has in the databases that already exist")
    void capacitySampleIndexes() {
        CapacitySampleIndexes declared = new CapacitySampleIndexes(90);

        assertEquals(CapacitySampleMongoRepositoryAdapter.COLLECTION_NAME, declared.collection());
        assertEquals(List.of("organisationId_1_policyId_1_measuredAt_1", "organisationId_1_policyId_1_measuredAt_-1", "measuredAt_1"), names(declared, index -> true));
        assertEquals(List.of("organisationId_1_policyId_1_measuredAt_1"), names(declared, index -> index.getOptions().isUnique()));
        assertEquals(List.of("measuredAt_1"), names(declared, index -> Long.valueOf(7776000L).equals(index.getOptions().getExpireAfter(TimeUnit.SECONDS))));
    }
}
