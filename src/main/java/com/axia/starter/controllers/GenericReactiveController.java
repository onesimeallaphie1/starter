package com.axia.starter.controllers;

import com.axia.starter.enums.LogicalOperator;
import com.axia.starter.enums.SearchOperator;
import com.axia.starter.exceptions.InvalidFilterException;
import com.axia.starter.exceptions.ListLimitExceededException;
import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.CustomPageRequest;
import com.axia.starter.request.FilterPolicy;
import com.axia.starter.request.FilterRequest;
import com.axia.starter.request.ResourceQuery;
import com.axia.starter.response.PageResponse;
import com.axia.starter.service.IService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Contrôleur CRUD réactif avec recherche, filtres, pagination et export.
 *
 * <p>Annoter la sous-classe avec {@code @RestController} (non hérité de cette classe) et
 * {@code @RequestMapping("/api/ressources")}, puis implémenter {@link #getSearchFields()} et {@link #getService()} :
 *
 * <pre>{@code
 * @RestController
 * @RequestMapping("/api/users")
 * public class UserController extends GenericReactiveController<User, UserDto, Long> {
 *     // ...
 *     @Override
 *     protected List<String> getSearchFields() {
 *         return List.of("name", "email");
 *     }
 * }
 * }</pre>
 *
 * <p>Les champs sur lesquels un client peut filtrer ou trier sont une liste
 * blanche : par défaut les champs de recherche, plus le champ de stabilité pour
 * le tri. Un champ absent de cette liste est refusé, ce qui évite qu'un client
 * trie ou filtre une colonne non prévue — dont une colonne sensible.
 *
 * @param <E>  type de l'entité persistée
 * @param <D>  type du DTO échangé avec le client
 * @param <ID> type de l'identifiant, porté par le chemin {@code /{id}}
 */
@RestController
public abstract class GenericReactiveController<E, D, ID> {

    /**
     * Plafond par défaut de {@code POST /list} quand aucune surcharge n'est fournie.
     */
    public static final int DEFAULT_MAX_LIST_SIZE = 1_000;

    /**
     * Instancié par la sous-classe concrète, via le conteneur Spring.
     */
    protected GenericReactiveController() {
    }

    /**
     * Colonnes balayées par le paramètre {@code query}, combinées en {@code OR}.
     *
     * <p>Obligatoire : une ressource abstraite ne peut pas les deviner.
     *
     * @return les propriétés Java concernées ; {@code null} est traité comme vide
     */
    protected abstract List<String> getSearchFields();

    /**
     * Service amont.
     *
     * @return le service exécutant les opérations
     */
    protected abstract IService<E, D, ID> getService();

    /**
     * Colonnes autorisées dans les filtres JSON. Par défaut : les champs de recherche.
     *
     * @return les propriétés filtrables
     */
    protected Set<String> getFilterableFields() {
        return new LinkedHashSet<>(searchFields());
    }

    /**
     * Colonnes autorisées au tri. Par défaut : champs filtrables + champ de stabilité.
     *
     * @return les propriétés triables
     */
    protected Set<String> getSortableFields() {
        LinkedHashSet<String> fields = new LinkedHashSet<>(getFilterableFields());
        String stableSortField = getStableSortField();
        if (stableSortField != null && !stableSortField.isBlank()) {
            fields.add(stableSortField);
        }
        return fields;
    }

    /**
     * Colonne ajoutée en dernier au {@code ORDER BY} pour un paging déterministe.
     *
     * <p>Renvoyer {@code null} pour une entité sans propriété {@code id}. Dans ce
     * cas, déclarez une colonne stable dans {@link #getSortableFields()}, faute de
     * quoi le paging ne sera plus garanti.
     *
     * @return la colonne de départage, ou {@code null} pour aucune
     */
    protected String getStableSortField() {
        return "id";
    }

    /**
     * Politique de sécurité appliquée aux filtres JSON.
     *
     * @return la politique, champs filtrables et tous opérateurs par défaut
     */
    protected FilterPolicy getFilterPolicy() {
        return FilterPolicy.builder(getFilterableFields()).build();
    }

    /**
     * Plafond de {@code POST /list}. Au-delà, le client doit paginer.
     *
     * @return le nombre maximal d'éléments renvoyés
     */
    protected int getMaxListSize() {
        return DEFAULT_MAX_LIST_SIZE;
    }

    /**
     * Nom du fichier proposé au téléchargement.
     *
     * @return le nom de fichier, {@code export.xlsx} par défaut
     */
    protected String getExportFileName() {
        return "export.xlsx";
    }

    /**
     * Crée une ressource.
     *
     * @param dto corps de la requête, validé
     * @return {@code 201 Created} et le DTO enregistré
     */
    @PostMapping
    public Mono<ResponseEntity<D>> create(@Valid @RequestBody D dto) {
        return getService().create(dto)
                .map(saved -> ResponseEntity.status(HttpStatus.CREATED).body(saved));
    }

    /**
     * Met à jour une ressource existante.
     *
     * @param id  identifiant ciblé
     * @param dto corps de la requête, validé ; son identifiant est ignoré
     * @return {@code 200 OK} et le DTO mis à jour
     * @throws com.axia.starter.exceptions.ResourceNotFoundException si rien ne correspond
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<D>> update(@PathVariable("id") ID id,
                                           @Valid @RequestBody D dto) {
        return getService().update(id, dto)
                .map(ResponseEntity::ok);
    }

    /**
     * Supprime une ressource.
     *
     * @param id identifiant ciblé
     * @return {@code 204 No Content}
     * @throws com.axia.starter.exceptions.ResourceNotFoundException si rien ne correspond
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> delete(@PathVariable("id") ID id) {
        return getService().delete(id)
                .thenReturn(ResponseEntity.noContent().build());
    }

    /**
     * Lit une ressource par son identifiant.
     *
     * @param id identifiant recherché
     * @return {@code 200 OK} et le DTO
     * @throws com.axia.starter.exceptions.ResourceNotFoundException si rien ne correspond
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<D>> findById(@PathVariable("id") ID id) {
        return getService().findById(id)
                .map(ResponseEntity::ok);
    }

    /**
     * Pagination simple : {@code GET /?query=&page=&size=&sort=name,desc}.
     *
     * <p>{@code sort} est lu sur la requête brute : Spring découperait sinon
     * {@code name,desc} en deux valeurs et perdrait la direction de tri.
     *
     * @param query    recherche plein texte, balayée en {@code OR} sur les champs déclarés
     * @param page     index de page, zéro-based
     * @param size     taille de page
     * @param exchange échange Servlet, utilisé pour lire le {@code sort} brut
     * @return {@code 200 OK} et la page de DTO
     */
    @GetMapping
    public Mono<ResponseEntity<PageResponse<D>>> search(
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size,
            ServerWebExchange exchange) {
        ResourceQuery resourceQuery = ResourceQuery.builder()
                .query(query)
                .pagination(CustomPageRequest.builder()
                        .page(page)
                        .size(size)
                        .sort(CustomPageRequest.parseSortParams(rawSortParams(exchange)))
                        .build())
                .build();
        return paginateQuery(resourceQuery);
    }

    /**
     * Liste non paginée, plafonnée par {@link #getMaxListSize()}.
     *
     * @param resourceQuery corps facultatif fournissant filtres et tri
     * @return {@code 200 OK} et la liste des DTO
     * @throws ListLimitExceededException si le plafond est dépassé
     */
    @PostMapping("/list")
    public Mono<ResponseEntity<List<D>>> list(@Valid @RequestBody(required = false) ResourceQuery resourceQuery) {
        int maximum = getMaxListSize();
        return getService().list(prepareConditionGroup(resourceQuery), resolvedSort(resourceQuery))
                .take((long) maximum + 1)
                .collectList()
                .flatMap(items -> {
                    if (items.size() > maximum) {
                        return Mono.error(new ListLimitExceededException(maximum));
                    }
                    return Mono.just(ResponseEntity.ok(items));
                });
    }

    /**
     * Pagine une recherche.
     *
     * @param resourceQuery corps facultatif fournissant recherche, filtres et pagination
     * @return {@code 200 OK} et la page de DTO
     */
    @PostMapping("/paginate")
    public Mono<ResponseEntity<PageResponse<D>>> paginate(
            @Valid @RequestBody(required = false) ResourceQuery resourceQuery) {
        return paginateQuery(resourceQuery);
    }

    /**
     * Exporte une recherche filtrée.
     *
     * @param resourceQuery corps facultatif fournissant recherche, filtres et tri
     * @return le fichier en pièce jointe
     * @throws com.axia.starter.exceptions.ExportNotConfiguredException si aucun exporteur
     */
    @PostMapping("/export")
    public Mono<ResponseEntity<byte[]>> export(
            @Valid @RequestBody(required = false) ResourceQuery resourceQuery) {
        return getService().export(prepareConditionGroup(resourceQuery), resolvedSort(resourceQuery))
                .map(this::buildExportResponse);
    }

    /**
     * Point d'extension pour la pagination, partagé par le GET et le POST.
     *
     * @param resourceQuery corps de la requête, éventuellement {@code null}
     * @return la page de DTO
     */
    protected Mono<ResponseEntity<PageResponse<D>>> paginateQuery(ResourceQuery resourceQuery) {
        ResourceQuery query = resourceQuery == null ? new ResourceQuery() : resourceQuery;
        CustomPageRequest pagination = paginationOf(query);
        Pageable pageable = pagination.toPageable(getSortableFields(), getStableSortField());
        return getService().paginate(prepareConditionGroup(query), pageable)
                .map(PageResponse::from)
                .map(ResponseEntity::ok);
    }

    /**
     * Tri validé et déterministe, également appliqué à {@code /list} et {@code /export}.
     *
     * @param resourceQuery corps de la requête, éventuellement {@code null}
     * @return le tri à appliquer
     * @throws com.axia.starter.exceptions.InvalidSortException si un champ est hors liste
     */
    protected Sort resolvedSort(ResourceQuery resourceQuery) {
        return paginationOf(resourceQuery).toPageable(getSortableFields(), getStableSortField()).getSort();
    }

    private CustomPageRequest paginationOf(ResourceQuery resourceQuery) {
        if (resourceQuery == null || resourceQuery.getPagination() == null) {
            return CustomPageRequest.builder().build();
        }
        return resourceQuery.getPagination();
    }

    /**
     * Valeurs brutes du paramètre {@code sort}, sans découpage sur virgule.
     */
    private List<String> rawSortParams(ServerWebExchange exchange) {
        if (exchange == null) {
            return List.of();
        }
        List<String> values = exchange.getRequest().getQueryParams().get("sort");
        return values == null ? List.of() : values;
    }

    /**
     * Construit l'arbre de filtres : recherche plein texte en {@code OR} sur les
     * champs déclarés, puis {@code AND} avec les filtres du client.
     *
     * <p>Les filtres du client sont validés par {@link #getFilterPolicy()} avant
     * toute construction de critère.
     *
     * @param resourceQuery corps de la requête, éventuellement {@code null}
     * @return la racine de l'arbre de critères
     * @throws InvalidFilterException si un champ ou un opérateur est refusé
     */
    protected ConditionGroup prepareConditionGroup(ResourceQuery resourceQuery) {
        ResourceQuery query = resourceQuery == null ? new ResourceQuery() : resourceQuery;
        ConditionGroup filters = query.filtersOrEmpty();
        getFilterPolicy().validate(filters);
        ConditionGroup root = ConditionGroup.builder().operator(LogicalOperator.AND).build();
        String search = query.normalizedQuery();

        if (!search.isEmpty()) {
            List<String> fields = searchFields();
            if (fields.isEmpty()) {
                throw new InvalidFilterException(
                        "Aucun champ de recherche n'est configuré pour cette ressource");
            }
            root.addGroup(ConditionGroup.builder()
                    .operator(LogicalOperator.OR)
                    .conditions(fields.stream()
                            .map(field -> FilterRequest.builder()
                                    .field(field)
                                    .operation(SearchOperator.LIKE)
                                    .value(search)
                                    .build())
                            .toList())
                    .build());
        }

        if (!filters.isEmpty()) {
            root.addGroup(filters);
        }
        return root;
    }

    /**
     * Emballe le fichier exporté dans une réponse en pièce jointe.
     *
     * @param data contenu du fichier
     * @return la réponse HTTP
     */
    protected ResponseEntity<byte[]> buildExportResponse(byte[] data) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(getExportFileName())
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(data);
    }

    private List<String> searchFields() {
        return Objects.requireNonNullElse(getSearchFields(), List.of());
    }
}
