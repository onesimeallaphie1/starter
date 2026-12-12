# Axia Starter

Starter **Spring Boot WebFlux + R2DBC** pour exposer rapidement des APIs CRUD avec :

- pagination déterministe
- tri multi-colonnes contrôlé
- filtres JSON (groupes AND/OR, opérateurs SQL)
- recherche plein-texte bornée aux colonnes que vous déclarez
- export Excel optionnel
- erreurs RFC 7807 (`ProblemDetail`)
- cloisonnement multi-tenant (une base partagée entre plusieurs organisations)

Cible : Java 25, Spring Boot 3.5, Apache License 2.0.

> Guide détaillé, cas par cas : [docs/usage.md](docs/usage.md).

## Installation

```xml
<dependency>
    <groupId>io.github.onesimeallaphie1</groupId>
    <artifactId>starter</artifactId>
    <version>1.2.0</version>
</dependency>
```

Le module est une librairie d’auto-configuration : pas d’`@SpringBootApplication` dans le starter. Ajoutez-le à votre application WebFlux / R2DBC.

Apache POI est **optionnel**. Déclarez `poi-ooxml` dans l’application seulement si vous exportez en Excel.

## Mise en place minimale

### 1. Entité et dépôt

```java
@Table("users")
public class User {
    @Id
    private Long id;
    private String name;
    private String email;
    private String status;
    // getters / setters
}

public interface UserRepository extends IGenericRepository<User, Long> {
}
```

Les noms utilisés dans les filtres et tris sont les **propriétés Java** de l’entité (R2DBC les mappe vers les colonnes).

### 2. Mapper MapStruct

```java
@Mapper(componentModel = "spring")
public interface UserMapper extends BaseMapper<User, UserDto> {
}
```

`updateEntityFromDto` ignore `id` pour ne pas écraser la clé primaire.

### 3. Service

```java
@Service
public class UserService extends GenericService<User, UserDto, Long> {

    public UserService(UserRepository repository,
                       UserMapper mapper,
                       GenericSpecificationBuilder specifications,
                       R2dbcEntityTemplate template) {
        super(repository, mapper, specifications, null, template, User.class);
    }
}
```

Passez un `PoiExporter<UserDto>` à la place de `null` pour activer `POST /export`.

### 4. Contrôleur

```java
@RestController
@RequestMapping("/api/users")
public class UserController extends GenericReactiveController<User, UserDto, Long> {

    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @Override
    protected IService<User, UserDto, Long> getService() {
        return users;
    }

    @Override
    protected List<String> getSearchFields() {
        return List.of("name", "email");
    }

    @Override
    protected Set<String> getFilterableFields() {
        return Set.of("name", "email", "status");
    }
}
```

Annotez la classe avec `@RestController` **et** `@RequestMapping`. `@RestController` n’est pas hérité de `GenericReactiveController` : sans lui, le contrôleur n’est pas détecté par Spring.

Par défaut :

- les champs filtrables = champs de recherche
- les champs triables = champs filtrables + `id`
- le dernier `ORDER BY` ajoute `id` pour un paging stable

Surchargez `getSortableFields()`, `getStableSortField()`, `getFilterPolicy()`, `getMaxListSize()` ou `getExportFileName()` si besoin.

Pour une entité sans propriété `id` (clé composite), surchargez `getStableSortField()`
en renvoyant `null` et déclarez explicitement vos champs triables. Sans champ de
stabilité, le paging n'est plus déterministe : ajoutez alors une colonne stable
(même composite) à `getSortableFields()`.

## Endpoints générés

Préfixe = votre `@RequestMapping`.

| Méthode | Chemin | Rôle |
| --- | --- | --- |
| `POST` | `/` | Création |
| `GET` | `/{id}` | Lecture |
| `PUT` | `/{id}` | Mise à jour |
| `DELETE` | `/{id}` | Suppression |
| `GET` | `/?query=&page=&size=&sort=` | Recherche + pagination simple |
| `POST` | `/paginate` | Pagination + filtres JSON |
| `POST` | `/list` | Liste non paginée (plafond 1000) |
| `POST` | `/export` | Excel (si un `Exporter` est branché) |

Pour un identifiant `String`, `GET /list` est interprété comme `findById("list")`. Préférez des UUID / Long, ou un préfixe d’API du type `/api/users`.

## Pagination et tri

### GET (cas simple)

```http
GET /api/users?query=ada&page=0&size=20&sort=name,desc&sort=email,asc
```

- `page` ≥ 0
- `size` entre 1 et 100 (défaut 20)
- au plus 3 champs `sort`
- format Spring : `champ` ou `champ,asc|desc`

Le paramètre `sort` est lu **sur la requête brute** : `sort=name,desc` est un seul couple
champ/direction, et non deux paramètres. Répétez `sort=` pour plusieurs colonnes.

Réponse :

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0,
  "first": true,
  "last": true,
  "sort": [
    { "field": "name", "direction": "DESC" },
    { "field": "id", "direction": "ASC" }
  ]
}
```

### POST `/paginate`

```json
{
  "query": "ada",
  "filters": {
    "operator": "and",
    "conditions": [
      { "field": "status", "operation": "eq", "value": "ACTIVE" }
    ]
  },
  "pagination": {
    "page": 0,
    "size": 20,
    "sort": [
      { "field": "name", "direction": "DESC" }
    ]
  }
}
```

`query` fait un `LIKE` insensible à la casse (contient) sur **tous** les champs de `getSearchFields()`, combiné en **OU**, puis **ET** avec `filters`.

Si `query` est renseigné alors qu’aucun champ de recherche n’est déclaré, l’API répond `400 INVALID_QUERY`.

`query` est limité à 200 caractères.

### Tri de `/list` et `/export`

`POST /list` et `POST /export` lisent aussi `pagination.sort`. Le tri est validé contre
la même liste blanche, et le champ de stabilité est ajouté : ces deux endpoints
renvoient donc un ordre déterministe. Sans `pagination`, le tri par défaut est le
champ de stabilité.

## Filtres

Racine : un `ConditionGroup`.

```json
{
  "operator": "and",
  "conditions": [
    { "field": "status", "operation": "in", "values": ["ACTIVE", "PENDING"] },
    { "field": "createdAt", "operation": "between", "value": "2026-01-01", "secondValue": "2026-12-31" }
  ],
  "groups": [
    {
      "operator": "or",
      "conditions": [
        { "field": "email", "operation": "endsWith", "value": "@axia.dev" },
        { "field": "email", "operation": "endsWith", "value": "@example.com" }
      ]
    }
  ]
}
```

`IN` accepte aussi `"value": ["ACTIVE", "PENDING"]`.  
`BETWEEN` accepte `"values": [début, fin]`.

| `operation` JSON | Signification |
| --- | --- |
| `eq` / `neq` | égal / différent (`null` → `IS NULL` / `IS NOT NULL`) |
| `like` | contient, insensible à la casse, `%` et `_` échappés |
| `startsWith` / `endsWith` | préfixe / suffixe |
| `notLike` | ne contient pas |
| `gt` `gte` `lt` `lte` | comparaisons |
| `in` / `notIn` | liste |
| `isNull` / `isNotNull` | nullité |
| `between` | intervalle inclusif |

L’échappement des jokers repose sur la barre oblique inverse, qui est le caractère
d’échappement **par défaut** de `LIKE` sur PostgreSQL, MySQL / MariaDB et H2 — le SQL
produit ne comporte pas de clause `ESCAPE` explicite. Sur un SGBD qui n’adopte pas ce
défaut (SQL Server notamment), ces opérateurs se comporteront differently : n’utilisez
pas `like` sur ce dialecte.

Les noms d’enum Java (`EQUALS`, `IN`, …) sont aussi acceptés.

Les chemins de relation (`user.name`) sont refusés : R2DBC ne joint pas tout seul.

`FilterPolicy` limite champs, opérateurs, profondeur (5), groupes (20), conditions (50) et taille des `in` (100). Exemple plus strict :

```java
@Override
protected FilterPolicy getFilterPolicy() {
    return FilterPolicy.builder(getFilterableFields())
            .allowedOperators(SearchOperator.EQUALS, SearchOperator.IN, SearchOperator.LIKE)
            .maxDepth(3)
            .build();
}
```

## Recherche programmatique (côté service)

```java
users.paginate(group -> group
                .eq("status", "ACTIVE")
                .orGroup()
                    .contains("name", "ada")
                    .contains("email", "ada")
                .end(),
        CustomPageRequest.builder().page(0).size(20).build());
```

Utile pour des règles métier (tenant, soft-delete) que le client ne doit pas pouvoir retirer. Composez-les **avant** d’appeler le builder, ou surchargez le service.

## Multi-tenant

Pour partager une base entre plusieurs organisations, faites implémenter `TenantAware` à l'entité. La propriété doit s'appeler `tenantId` :

```java
@Table("employees")
public class Employee implements TenantAware<UUID> {
    @Id
    private Long id;
    private UUID tenantId;
    private String name;
    // getters / setters
}
```

Déclarez ensuite comment trouver le tenant d'une requête, par exemple à partir du jeton :

```java
@Bean
TenantResolver tenantResolver() {
    return exchange -> ReactiveSecurityContextHolder.getContext()
            .map(security -> security.getAuthentication().getPrincipal())
            .ofType(Jwt.class)
            .mapNotNull(jwt -> jwt.getClaimAsString("tenant_id"))
            .map(UUID::fromString);
}
```

Le starter enregistre alors `TenantWebFilter`, qui place ce tenant dans le contexte Reactor (`TenantContext`). Pour une entité `TenantAware`, `GenericService` :

- limite les lectures, listes, paginations, comptages et exports au tenant courant. Le filtre englobe celui du client, qui ne peut donc pas en sortir avec un groupe `or` ;
- impose le tenant courant à la création, quelle que soit la valeur envoyée ;
- empêche une mise à jour de changer le tenant d'une ligne ;
- répond `404` pour une ligne d'un autre tenant, comme si elle n'existait pas ;
- refuse toute opération sans tenant courant (`403 TENANT_REQUIRED`).

Le type de l'identifiant transporté par `TenantContext` doit être celui de la propriété `tenantId` (ici `UUID`).

Hors requête HTTP (tâche planifiée, consommateur de messages…), positionnez le tenant vous-même :

```java
employees.list(group -> group.eq("status", "ACTIVE"))
        .contextWrite(TenantContext.withTenant(tenantId));
```

Seul `GenericService` cloisonne. Les appels directs au dépôt (`IGenericRepository`) ou au `R2dbcEntityTemplate` ne le font pas. Dans un service, passez vos critères par `scoped(criteria)` et lisez le tenant avec `currentTenant()`. En complément, la sécurité par ligne de PostgreSQL (RLS) reste un bon filet de sécurité.

Les entités qui n'implémentent pas `TenantAware` (référentiels communs, table des tenants…) ne sont pas cloisonnées.

## Export Excel

```java
new PoiExporter<>(UserDto.class);
new PoiExporter<>(UserDto.class, "Users", true, 5_000, false);
```

Annotez les champs du DTO :

```java
public class UserDto {
    @ExcelColumn(name = "Nom", order = 1)
    private String name;
}
```

Limite par défaut : 10 000 lignes (`400 EXPORT_LIMIT_EXCEEDED`).  
Sans exporteur : `501 EXPORT_NOT_CONFIGURED`.

## Erreurs

Toutes les erreurs du starter sont des `ProblemDetail` avec `code` et `timestamp`.

| Code | HTTP |
| --- | --- |
| `RESOURCE_NOT_FOUND` | 404 |
| `INVALID_QUERY` | 400 (filtre, tri, spécification, page, critère R2DBC rejeté) |
| `VALIDATION_ERROR` | 400 Bean Validation |
| `INVALID_REQUEST` | 400 corps JSON |
| `LIST_LIMIT_EXCEEDED` | 400 |
| `EXPORT_LIMIT_EXCEEDED` | 400 |
| `EXPORT_NOT_CONFIGURED` | 501 |
| `TENANT_REQUIRED` | 403 (entité `TenantAware` sans tenant courant) |
| `EXPORT_FAILED` | 500 |

Les deux premiers disent que le client a demandé trop d'éléments : `400` et non `413`,
car `413` décrit la taille de la requête, alors que la requête est minuscule — c'est le
résultat qui serait trop volumineux.

Le starter nePose **pas** de `@ExceptionHandler(Exception.class)` : une panne inattendue
reste une 500 standard de Spring plutôt qu’un message bidon. Ajoutez le vôtre si vous
préférez une enveloppe uniforme, en veillant à laisser passer les exceptions techniques
(authentification, 404 de routage…).

`GenericErrorHandler` est priorisé au plus bas : un `@RestControllerAdvice` déclaré dans
votre application est donc consulté **avant** lui et peut prendre le dessus sur les
exceptions du starter. Pour un format maison sur ces erreurs, redéclarez un bean
`GenericErrorHandler` (déjà conditionnel à `@ConditionalOnMissingBean`).

## Hooks du service

`beforeCreate` / `afterCreate` / `beforeUpdate` / `afterUpdate` / `beforeDelete` / `afterDelete` / `afterFetch` / `afterFetchList`.

Retournez `Mono.empty()` par défaut, ou `Mono.error(...)` pour refuser une opération.

## Auto-configuration

Le starter enregistre :

- `GenericSpecificationBuilder`
- `GenericErrorHandler` (applications WebFlux uniquement)
- `TenantWebFilter` (applications WebFlux qui déclarent un `TenantResolver`)

Les deux s’effacent si vous exposez le même type de bean.

## Publier sur Maven Central

Le profil Maven `release` attache sources, javadoc, signature GPG et publication Central.

Voir [docs/gpg-migration.md](docs/gpg-migration.md) pour déplacer une clé GPG d’une machine à l’autre.

## Licence

Apache License 2.0. Voir [LICENSE](LICENSE).
