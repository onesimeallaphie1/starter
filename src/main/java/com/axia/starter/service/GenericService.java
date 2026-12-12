package com.axia.starter.service;

import com.axia.starter.exceptions.ExportException;
import com.axia.starter.exceptions.ExportLimitExceededException;
import com.axia.starter.exceptions.ExportNotConfiguredException;
import com.axia.starter.exceptions.ResourceNotFoundException;
import com.axia.starter.export.Exporter;
import com.axia.starter.export.LimitedExporter;
import com.axia.starter.mapper.BaseMapper;
import com.axia.starter.repository.IGenericRepository;
import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.CustomPageRequest;
import com.axia.starter.specification.GenericSpecificationBuilder;
import com.axia.starter.specification.SpecificationBuilder;
import com.axia.starter.tenant.TenantAware;
import com.axia.starter.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.Query;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Service CRUD réactif : mapping DTO/entité, critères R2DBC, pagination et export.
 *
 * <p>À étendre par l'application, qui fournit le dépôt, le mapper et le
 * {@link R2dbcEntityTemplate} :
 *
 * <pre>{@code
 * @Service
 * public class UserService extends GenericService<User, UserDto, Long> {
 *     public UserService(UserRepository repository, UserMapper mapper,
 *                        GenericSpecificationBuilder specifications,
 *                        R2dbcEntityTemplate template) {
 *         super(repository, mapper, specifications, null, template, User.class);
 *     }
 * }
 * }</pre>
 *
 * <p>Le 4ᵉ argument est l'exporteur : {@code null} pour désactiver
 * {@code POST /export}, ou un {@link com.axia.starter.export.PoiExporter} pour
 * l'activer.
 *
 * <p>Le cycle de vie d'un appel est modifiable en surchargeant les points
 * d'extension {@code beforeCreate}, {@code afterCreate}, {@code beforeUpdate},
 * {@code afterUpdate}, {@code beforeDelete}, {@code afterDelete},
 * {@code afterFetch} et {@code afterFetchList}. Renvoyer
 * {@link Mono#error(Throwable)} depuis un point d'extension suffit à refuser
 * l'opération.
 *
 * <p>Si l'entité implémente {@link TenantAware}, toutes les opérations sont
 * cloisonnées au tenant du {@link TenantContext} : voir {@link TenantAware}.
 * Les appels directs au dépôt ou au {@link R2dbcEntityTemplate} ne le sont pas.
 *
 * @param <E>  type de l'entité persistée
 * @param <D>  type du DTO échangé avec le client
 * @param <ID> type de l'identifiant
 */
public abstract class GenericService<E, D, ID> implements IService<E, D, ID> {

    /** Dépôt R2DBC de l'entité. */
    protected final IGenericRepository<E, ID> repository;

    /** Conversion entité / DTO. */
    protected final BaseMapper<E, D> mapper;

    /** Construction des critères R2DBC. */
    protected final GenericSpecificationBuilder genericSpecificationBuilder;

    /** Exporteur configuré, {@code null} si l'export est désactivé. */
    protected final Exporter<D> exporter;

    /** Modèle R2DBC, pour les requêtes qui contournent le dépôt. */
    protected final R2dbcEntityTemplate template;

    /** Classe de l'entité, requise par le modèle R2DBC. */
    protected final Class<E> entityClass;

    /** {@code true} si l'entité est cloisonnée par tenant. */
    protected final boolean tenantAware;

    /**
     * Construit le service. Les champs obligatoires ne peuvent pas être
     * {@code null} ; l'exporteur, lui, l'est volontairement.
     *
     * @param repository              dépôt R2DBC de l'entité
     * @param mapper                  conversion entité / DTO
     * @param genericSpecificationBuilder construction des critères
     * @param exporter                exporteur, ou {@code null} pour désactiver l'export
     * @param template                modèle R2DBC, pour les requêtes non-CRUD
     * @param entityClass             classe de l'entité, requise par {@code template}
     * @throws NullPointerException si un argument obligatoire est {@code null}
     */
    protected GenericService(IGenericRepository<E, ID> repository,
                             BaseMapper<E, D> mapper,
                             GenericSpecificationBuilder genericSpecificationBuilder,
                             Exporter<D> exporter,
                             R2dbcEntityTemplate template,
                             Class<E> entityClass) {
        this.repository = Objects.requireNonNull(repository);
        this.mapper = Objects.requireNonNull(mapper);
        this.genericSpecificationBuilder = Objects.requireNonNull(genericSpecificationBuilder);
        this.exporter = exporter;
        this.template = Objects.requireNonNull(template);
        this.entityClass = Objects.requireNonNull(entityClass);
        this.tenantAware = TenantAware.class.isAssignableFrom(entityClass);
    }

    @Override
    public Mono<D> findById(ID id) {
        return requiredEntity(findInTenant(id), id)
                .map(mapper::toDto)
                .flatMap(this::afterFetch);
    }

    @Override
    public Mono<D> create(D dto) {
        Objects.requireNonNull(dto);
        return currentTenantIfAware()
                .flatMap(tenant -> beforeCreate(dto)
                        .then(Mono.defer(() -> repository.save(assignTenant(mapper.toEntity(dto), tenant)))))
                .flatMap(saved -> afterCreate(saved, dto).thenReturn(mapper.toDto(saved)));
    }

    @Override
    public Mono<D> update(ID id, D dto) {
        Objects.requireNonNull(dto);
        return requiredEntity(findInTenant(id), id)
                .flatMap(entity -> {
                    Object tenant = tenantOf(entity);
                    mapper.updateEntityFromDto(dto, entity);
                    restoreTenant(entity, tenant);
                    return beforeUpdate(entity, dto).thenReturn(entity);
                })
                .flatMap(repository::save)
                .flatMap(updated -> afterUpdate(updated, dto).thenReturn(mapper.toDto(updated)));
    }

    @Override
    public Mono<Void> delete(ID id) {
        return requiredEntity(findInTenant(id), id)
                .flatMap(entity -> beforeDelete(entity)
                        .then(repository.deleteById(id))
                        .then(afterDelete(entity)));
    }

    @Override
    public Flux<D> list(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer) {
        return select(buildFrom(builderConsumer));
    }

    @Override
    public Mono<Page<D>> paginate(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer,
                                  CustomPageRequest pageRequest) {
        Objects.requireNonNull(pageRequest);
        return paginate(buildFrom(builderConsumer), pageRequest.toPageable());
    }

    @Override
    public Mono<Page<D>> paginate(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer,
                                  Pageable pageable) {
        return paginate(buildFrom(builderConsumer), pageable);
    }

    @Override
    public Mono<byte[]> export(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer) {
        return export(buildFrom(builderConsumer));
    }

    @Override
    public Flux<D> list(ConditionGroup conditionGroup) {
        return list(conditionGroup, Sort.unsorted());
    }

    @Override
    public Flux<D> list(ConditionGroup conditionGroup, Sort sort) {
        return select(genericSpecificationBuilder.build(conditionGroup), sort);
    }

    @Override
    public Mono<Page<D>> paginate(ConditionGroup conditionGroup, CustomPageRequest pageRequest) {
        Objects.requireNonNull(pageRequest);
        return paginate(genericSpecificationBuilder.build(conditionGroup), pageRequest.toPageable());
    }

    @Override
    public Mono<Page<D>> paginate(ConditionGroup conditionGroup, Pageable pageable) {
        return paginate(genericSpecificationBuilder.build(conditionGroup), pageable);
    }

    @Override
    public Mono<byte[]> export(ConditionGroup conditionGroup) {
        return export(conditionGroup, Sort.unsorted());
    }

    @Override
    public Mono<byte[]> export(ConditionGroup conditionGroup, Sort sort) {
        return export(genericSpecificationBuilder.build(conditionGroup), sort);
    }

    private Flux<D> select(Criteria criteria) {
        return select(criteria, Sort.unsorted());
    }

    private Flux<D> select(Criteria criteria, Sort sort) {
        return scoped(criteria).flatMapMany(scopedCriteria -> {
            Query query = Query.query(scopedCriteria);
            if (sort != null && sort.isSorted()) {
                query = query.sort(sort);
            }
            return template.select(query, entityClass)
                    .map(mapper::toDto)
                    .concatMap(this::afterFetchList);
        });
    }

    private Mono<Page<D>> paginate(Criteria criteria, Pageable pageable) {
        Objects.requireNonNull(pageable);
        return scoped(criteria).flatMap(scopedCriteria -> paginateScoped(scopedCriteria, pageable));
    }

    private Mono<Page<D>> paginateScoped(Criteria criteria, Pageable pageable) {
        Query contentQuery = Query.query(criteria)
                .sort(pageable.getSort())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize());

        Mono<List<D>> content = template.select(contentQuery, entityClass)
                .map(mapper::toDto)
                .concatMap(this::afterFetchList)
                .collectList();
        Mono<Long> total = template.count(Query.query(criteria), entityClass);

        return Mono.zip(content, total)
                .map(result -> new PageImpl<>(result.getT1(), pageable, result.getT2()));
    }

    private Mono<byte[]> export(Criteria criteria) {
        return export(criteria, Sort.unsorted());
    }

    private Mono<byte[]> export(Criteria criteria, Sort sort) {
        if (exporter == null) {
            return Mono.error(new ExportNotConfiguredException());
        }
        int maximumRows = maximumRows(exporter);
        Flux<D> selected = select(criteria, sort);
        if (maximumRows < Integer.MAX_VALUE) {
            selected = selected.take((long) maximumRows + 1);
        }
        return selected.collectList()
                .flatMap(entities -> {
                    if (entities.size() > maximumRows) {
                        return Mono.error(new ExportLimitExceededException(maximumRows, entities.size()));
                    }
                    return runExporter(entities);
                });
    }

    private int maximumRows(Exporter<?> configuredExporter) {
        if (configuredExporter instanceof LimitedExporter<?> limitedExporter) {
            return limitedExporter.getMaximumRows();
        }
        return Integer.MAX_VALUE;
    }

    private Mono<byte[]> runExporter(List<D> entities) {
        return Mono.fromCallable(() -> exporter.export(entities))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(error -> error instanceof ExportException
                                || error instanceof ExportLimitExceededException
                        ? error
                        : new ExportException("Échec de l'export", error));
    }

    private Criteria buildFrom(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer) {
        Objects.requireNonNull(builderConsumer);
        SpecificationBuilder<E> builder = SpecificationBuilder.create(genericSpecificationBuilder);
        builderConsumer.accept(builder.and());
        return builder.build();
    }

    /**
     * Tenant courant, pour les traitements propres à un service.
     *
     * @return le tenant courant ; une erreur
     *         {@link com.axia.starter.exceptions.TenantRequiredException} s'il n'y en a pas
     */
    protected Mono<Object> currentTenant() {
        return TenantContext.required();
    }

    /**
     * Ajoute le filtre du tenant courant à des critères, si l'entité est cloisonnée.
     * À utiliser dans les requêtes {@link R2dbcEntityTemplate} écrites à la main.
     *
     * @param criteria critères métier, éventuellement vides
     * @return les critères, restreints au tenant courant si l'entité est {@link TenantAware}
     */
    protected Mono<Criteria> scoped(Criteria criteria) {
        if (!tenantAware) {
            return Mono.just(criteria);
        }
        return currentTenant().map(tenant -> {
            Criteria tenantCriteria = Criteria.where(TenantAware.TENANT_PROPERTY).is(tenant);
            return criteria == null || criteria.isEmpty() ? tenantCriteria : tenantCriteria.and(criteria);
        });
    }

    private Mono<Optional<Object>> currentTenantIfAware() {
        return tenantAware ? currentTenant().map(Optional::of) : Mono.just(Optional.empty());
    }

    private Mono<E> findInTenant(ID id) {
        if (!tenantAware) {
            return repository.findById(id);
        }
        return currentTenant().flatMap(tenant -> repository.findById(id)
                .filter(entity -> Objects.equals(tenantOf(entity), tenant)));
    }

    private Object tenantOf(E entity) {
        return tenantAware ? ((TenantAware<?>) entity).getTenantId() : null;
    }

    @SuppressWarnings("unchecked")
    private E assignTenant(E entity, Optional<Object> tenant) {
        tenant.ifPresent(id -> ((TenantAware<Object>) entity).setTenantId(id));
        return entity;
    }

    private void restoreTenant(E entity, Object tenant) {
        if (tenantAware) {
            assignTenant(entity, Optional.of(tenant));
        }
    }

    private Mono<E> requiredEntity(Mono<E> source, ID id) {
        return source.switchIfEmpty(Mono.defer(() -> Mono.error(
                new ResourceNotFoundException("Ressource introuvable avec l'identifiant " + id))));
    }

    /**
     * Appelé avant l'enregistrement d'une création.
     *
     * @param dto DTO reçu du client
     * @return un {@link Mono} vide pour poursuivre
     */
    protected Mono<Void> beforeCreate(D dto) {
        return Mono.empty();
    }

    /**
     * Appelé après l'enregistrement d'une création.
     *
     * @param created entité enregistrée, identifiant renseigné
     * @param dto     DTO reçu du client
     * @return un {@link Mono} vide pour poursuivre
     */
    protected Mono<Void> afterCreate(E created, D dto) {
        return Mono.empty();
    }

    /**
     * Appelé après la recopie du DTO, avant l'enregistrement.
     *
     * @param toUpdate entité modifiée sur place, pas encore enregistrée
     * @param dto      DTO reçu du client
     * @return un {@link Mono} vide pour poursuivre
     */
    protected Mono<Void> beforeUpdate(E toUpdate, D dto) {
        return Mono.empty();
    }

    /**
     * Appelé après l'enregistrement d'une mise à jour.
     *
     * @param updated entité enregistrée
     * @param dto     DTO reçu du client
     * @return un {@link Mono} vide pour poursuivre
     */
    protected Mono<Void> afterUpdate(E updated, D dto) {
        return Mono.empty();
    }

    /**
     * Appelé avant la suppression.
     *
     * @param toDelete entité qui va être supprimée
     * @return un {@link Mono} vide pour poursuivre
     */
    protected Mono<Void> beforeDelete(E toDelete) {
        return Mono.empty();
    }

    /**
     * Appelé après la suppression effective.
     *
     * @param entity entité supprimée
     * @return un {@link Mono} vide pour poursuivre
     */
    protected Mono<Void> afterDelete(E entity) {
        return Mono.empty();
    }

    /**
     * Complète un DTO après lecture unitaire.
     *
     * @param dto DTO converti
     * @return le DTO à exposer
     */
    protected Mono<D> afterFetch(D dto) {
        return Mono.just(dto);
    }

    /**
     * Complète un DTO après lecture en liste. Traité séquentiellement, pour éviter
     * les requêtes N+1 concurrentes.
     *
     * @param dto DTO converti
     * @return le DTO à exposer
     */
    protected Mono<D> afterFetchList(D dto) {
        return Mono.just(dto);
    }
}
