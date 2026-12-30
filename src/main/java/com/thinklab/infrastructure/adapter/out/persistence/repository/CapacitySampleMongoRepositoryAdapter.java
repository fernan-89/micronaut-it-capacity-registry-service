package com.thinklab.infrastructure.adapter.out.persistence.repository;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import com.mongodb.reactivestreams.client.MongoCollection;
import com.thinklab.domain.model.CapacitySample;
import com.thinklab.domain.repository.CapacitySampleRepository;
import com.thinklab.infrastructure.adapter.out.persistence.entity.CapacitySampleDocument;
import com.thinklab.infrastructure.adapter.out.persistence.entity.CapacitySampleDocument.CapacitySamplePersistenceMapper;
import com.thinklab.kit.data.MongoFailures;
import com.thinklab.kit.data.ServiceDatabase;
import jakarta.inject.Singleton;
import org.bson.conversions.Bson;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * MongoDB Reactive Repository Adapter for the CapacitySample aggregate, raw reactive-streams driver. Samples are only ever inserted. The unique
 * {@code (organisationId, policyId, measuredAt)} index is what makes a repeated report the same sample: the loser of an insert reads the
 * stored one (ADR-030).
 */
@Singleton
public class CapacitySampleMongoRepositoryAdapter implements CapacitySampleRepository {

    static final String COLLECTION_NAME = "capacity_samples";
    private static final String FIELD_ID = "_id";
    private static final String FIELD_ORGANISATION = "organisationId";
    private static final String FIELD_POLICY = "policyId";
    private static final String FIELD_MEASURED_AT = "measuredAt";

    private final ServiceDatabase database;

    public CapacitySampleMongoRepositoryAdapter(ServiceDatabase database) {
        this.database = database;
    }

    private MongoCollection<CapacitySampleDocument> getCollection() {
        return database.collection(COLLECTION_NAME, CapacitySampleDocument.class);
    }

    @Override
    public Mono<Stored> create(CapacitySample sample) {
        return Mono.from(getCollection().insertOne(CapacitySamplePersistenceMapper.toDocument(sample)))
                .map(result -> new Stored(sample, true))
                .onErrorResume(MongoFailures::isDuplicateKey, error -> findByNaturalKey(sample.getOrganisationId(), sample.getPolicyId(), sample.getMeasuredAt()).map(existing -> new Stored(existing, false)));
    }

    @Override
    public Mono<CapacitySample> findByNaturalKey(UUID organisationId, UUID policyId, Instant measuredAt) {
        return Mono.from(getCollection().find(Filters.and(Filters.eq(FIELD_ORGANISATION, organisationId), Filters.eq(FIELD_POLICY, policyId),
                        Filters.eq(FIELD_MEASURED_AT, measuredAt))).first())
                .map(CapacitySamplePersistenceMapper::toDomain);
    }

    @Override
    public Mono<CapacitySample> findById(UUID id, UUID organisationId) {
        return Mono.from(getCollection().find(Filters.and(Filters.eq(FIELD_ID, id), Filters.eq(FIELD_ORGANISATION, organisationId))).first())
                .map(CapacitySamplePersistenceMapper::toDomain);
    }

    @Override
    public Flux<CapacitySample> findAll(UUID organisationId, UUID policyId, int limit) {
        Bson filter = policyId == null ? Filters.eq(FIELD_ORGANISATION, organisationId)
                : Filters.and(Filters.eq(FIELD_ORGANISATION, organisationId), Filters.eq(FIELD_POLICY, policyId));
        return Flux.from(getCollection().find(filter).sort(Sorts.descending(FIELD_MEASURED_AT)).limit(limit)).map(CapacitySamplePersistenceMapper::toDomain);
    }

    @Override
    public Flux<CapacitySample> findSince(UUID organisationId, UUID policyId, Instant since) {
        Bson filter = Filters.and(Filters.eq(FIELD_ORGANISATION, organisationId), Filters.eq(FIELD_POLICY, policyId), Filters.gte(FIELD_MEASURED_AT, since));
        return Flux.from(getCollection().find(filter).sort(Sorts.descending(FIELD_MEASURED_AT)).limit(MAX_TREND_POINTS))
                .map(CapacitySamplePersistenceMapper::toDomain)
                .collectList()
                .flatMapMany(newestFirst -> {
                    List<CapacitySample> oldestFirst = newestFirst.reversed();
                    return Flux.fromIterable(oldestFirst);
                });
    }
}
