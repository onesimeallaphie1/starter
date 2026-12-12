# Guide d'utilisation

Documentation détaillée du starter. Le [Readme](../Readme.md) donne la vue d'ensemble ;
ce guide couvre le cas par cas.

## Sommaire

1. [Installation](#1-installation)
2. [Déclarer une ressource](#2-déclarer-une-ressource)
3. [Comprendre les paramètres de requête](#3-comprendre-les-paramètres-de-requête)
4. [Filtres JSON en détail](#4-filtres-json-en-détail)
5. [Recherche plein texte](#5-recherche-plein-texte)
6. [Pagination et tri](#6-pagination-et-tri)
7. [Sécuriser les filtres](#7-sécuriser-les-filtres)
8. [Règles métier côté service](#8-règles-métier-côté-service)
9. [Export Excel](#9-export-excel)
10. [Erreurs](#10-erreurs)
11. [Auto-configuration](#11-auto-configuration)
12. [Publier une version](#12-publier-une-version)

---

## 1. Installation

```xml
<dependency>
    <groupId>io.github.onesimeallaphie1</groupId>
    <artifactId>starter</artifactId>
    <version>1.2.0</version>
</dependency>
```

Prérequis : Java 25, Spring Boot 3.5, une source de données R2DBC
(PostgreSQL, MySQL, H2 en base mémoire…).

Apache POI est **optionnel** : déclarez `poi-ooxml` dans l'application seulement si vous
exportez en Excel.

Le starter est une librairie d'auto-configuration. Il ne contient **pas**
`@SpringBootApplication` : votre application reste la seule à la démarrer.

## 2. Déclarer une ressource

Quatre étapes : entité, dépôt, mapper, service, contrôleur.

### Entité et dépôt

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

Les noms utilisés dans les filtres et les tris sont les **propriétés Java** de l'entité.
R2DBC les convertit en colonnes ; ne mettez jamais le nom de la colonne SQL dans une requête
client.

### Mapper MapStruct

```java
@Mapper(componentModel = "spring")
public interface UserMapper extends BaseMapper<User, UserDto> {
}
```

`BaseMapper` fournit `toDto`, `toEntity` et `updateEntityFromDto`. Ce dernier ignore `id`
pour ne pas écraser la clé primaire.

### Service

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

Le 4ᵉ argument est l'exporteur. Passez `new PoiExporter<>(UserDto.class)` pour activer
`POST /export`, `null` sinon.

### Contrôleur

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

Annotez la classe avec `@RestController` **et** `@RequestMapping` : `@RestController` n’est pas hérité de la classe de base, et sans lui le contrôleur n’est pas détecté par Spring.

### Points d'extension du contrôleur

| Méthode | Rôle | Défaut |
| --- | --- | --- |
| `getSearchFields()` | colonnes balayées par `query` | **obligatoire** |
| `getFilterableFields()` | colonnes autorisées dans les filtres | champs de recherche |
| `getSortableFields()` | colonnes autorisées au tri | filtrables + champ stable |
| `getStableSortField()` | colonne ajoutée en fin d'`ORDER BY` | `id` |
| `getFilterPolicy()` | politique de sécurité des filtres | tous champs + tous opérateurs |
| `getMaxListSize()` | plafond de `POST /list` | 1000 |
| `getExportFileName()` | nom du fichier exporté | `export.xlsx` |

## 3. Comprendre les paramètres de requête

Tous les endpoints de lecture acceptent le même corps `ResourceQuery` :

```json
{
  "query": "ada",
  "filters": { "...": "voir section 4" },
  "pagination": {
    "page": 0,
    "size": 20,
    "sort": [{ "field": "name", "direction": "DESC" }]
  }
}
```

Le corps est **optionnel** : `POST /paginate` avec un corps vide ou absent renvoie la
première page sans filtre.

| Champ | Type | Défaut | Contrainte |
| --- | --- | --- | --- |
| `query` | `string` | `null` | 200 caractères max |
| `filters` | `ConditionGroup` | `null` | voir `FilterPolicy` |
| `pagination.page` | `int` | `0` | ≥ 0 |
| `pagination.size` | `int` | `20` | 1 à 100 |
| `pagination.sort` | `SortRequest[]` | `[]` | 3 éléments max |

`sortBy` / `direction` existent encore comme solution de repli quand `sort` est vide
(usage programmatique). Si `sort` est renseigné, il gagne.

Quand ni `sort` ni `sortBy` ne sont fournis, aucun tri n'est demandé par le client :
c'est alors le **champ de stabilité** qui est appliqué. Une entité à clé composite
(sans propriété `id`) qui renvoie `null` de `getStableSortField()` se retrouve donc
sans tri — le paging n'est plus déterministe, à défaut d'une colonne stable déclarée
dans `getSortableFields()`.

## 4. Filtres JSON en détail

Un `ConditionGroup` est un nœud d'arbre :

```json
{
  "operator": "and",
  "conditions": [{ "field": "status", "operation": "eq", "value": "ACTIVE" }],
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

`operator` combine les `conditions` **et** les `groups` du même niveau. Un sous-groupe est
regroupé entre parenthèses, donc la priorité est respected à tous les niveaux :

```json
{ "operator": "and", "conditions": [{"field":"a","operation":"eq","value":1}],
  "groups": [{"operator":"or","conditions":[
      {"field":"b","operation":"eq","value":2},
      {"field":"c","operation":"eq","value":3}]}]}
```

→ `a = 1 AND (b = 2 OR c = 3)`. Cette propriété est verrouillée par les tests de
`CriteriaSqlTest`.

### Opérateurs

| `operation` | Valeur attendue | SQL |
| --- | --- | --- |
| `eq` | scalaire, `null` → `IS NULL` | `= / IS NULL` |
| `neq` | scalaire, `null` → `IS NOT NULL` | `!= / IS NOT NULL` |
| `like` | texte | `LIKE '%v%'` insensible à la casse |
| `notLike` | texte | `NOT LIKE '%v%'` |
| `startsWith` | texte | `LIKE 'v%'` |
| `endsWith` | texte | `LIKE '%v'` |
| `gt` / `gte` / `lt` / `lte` | comparable | `> / >= / < / <=` |
| `in` / `notIn` | `values` ou `value` tableau | `IN / NOT IN` |
| `isNull` / `isNotNull` | — | `IS NULL / IS NOT NULL` |
| `between` | `value` + `secondValue`, ou `values: [début, fin]` | `BETWEEN` inclusif |

Deux écritures sont acceptées pour les listes, au choix :

```json
{ "field": "status", "operation": "in", "values": ["ACTIVE", "PENDING"] }
{ "field": "status", "operation": "in", "value": ["ACTIVE", "PENDING"] }
```

et pour les intervalles :

```json
{ "field": "createdAt", "operation": "between", "value": "2026-01-01", "secondValue": "2026-12-31" }
{ "field": "createdAt", "operation": "between", "values": ["2026-01-01", "2026-12-31"] }
```

Les noms d'énumération Java sont aussi acceptés : `"EQUALS"`, `"IN"`, `"BETWEEN"`, etc.

### Valeurs et types

`value` est un `Object` désérialisé par Jackson. Envoyez le type attendu par votre
colonne : un `LocalDate` pour une date, un nombre pour un numérique. Une valeur textuelle
sur une colonne numérique est rejetée par le pilote (`400 INVALID_QUERY`), pas par le
starter — la conversion reste sous la responsabilité du mapping R2DBC.

Les métacaractères `%` et `_` saisis dans une valeur `like` sont échappés : une recherche
sur `100%` cherche littéralement `100%`.

### Ce qui est refusé

- Les chemins de relation (`user.name`) : R2DBC ne joint pas tout seul.
- Les colonnes hors de `getFilterableFields()`.
- Les opérateurs hors de la politique.
- Les groupes plus profonds que `maxDepth`.

Un `null` dans une liste `in` est refusé : `IN (1, NULL)` ne veut rien dire en SQL.

## 5. Recherche plein texte

`query` applique un `LIKE '%terme%'` insensible à la casse sur **chacun** des champs de
`getSearchFields()`, combinés en **OU** :

```sql
(name LIKE '%ada%' OR email LIKE '%ada%') AND (status = 'ACTIVE')
```

Autrement dit : `query` ET `filters`. C'est le comportement attendu d'une barre de
recherche au-dessus d'une liste filtrable.

Si `query` est fourni alors que `getSearchFields()` renvoie une liste vide, la requête est
rejetée (`400`) plutôt que de renvoyer toute la table silencieusement.

> `LIKE '%terme%'` ne peut pas utiliser un index B-tree. C'est un choix assumé : sur de
> gros volumes, préférez un index trigramme (PostgreSQL `pg_trgm`) ou un index
> full-text, et exposez-les via un contrôleur dédié.

## 6. Pagination et tri

### Deux syntaxes de tri

`GET` — paramètres de requête, style Spring MVC :

```http
GET /api/users?query=ada&page=0&size=20&sort=name,desc&sort=email,asc
```

`sort` est lu sur la requête brute, donc `name,desc` reste **un** couple champ/direction.
Répétez `sort=` pour enchaîner les colonnes. Sans `sort`, le tri par défaut est le champ
de stabilité.

`POST` — corps JSON, pour un tri multi-colonnes explicite :

```json
{ "pagination": { "page": 0, "size": 20,
    "sort": [{ "field": "name", "direction": "DESC" },
             { "field": "email", "direction": "ASC" }] } }
```

### Paging stable

Le dernier `ORDER BY` reçoit le champ de stabilité (`id` par défaut) s'il n'est pas déjà
trié. Sans cela, deux lignes de même `name` peuvent changer de page d'une requête à
l'autre et le client voit des doublons ou des trous.

```json
"sort": [
  { "field": "name", "direction": "DESC" },
  { "field": "id",   "direction": "ASC" }
]
```

Le tri est **borné** : un champ hors de `getSortableFields()` donne `400`, on ne peut pas
faire `ORDER BY` sur une colonne non indexée par accident.

### Réponse

```json
{
  "content": [ { "id": 1, "name": "Ada" } ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "first": true,
  "last": true,
  "sort": [ { "field": "id", "direction": "ASC" } ]
}
```

`totalElements` vient d'un `COUNT` exécuté en parallèle du `SELECT`.

### Hors pagination

`POST /list` renvoie un tableau JSON, plafonné à `getMaxListSize()` (1000 par défaut).
Au-delà : `400 LIST_LIMIT_EXCEEDED` — le client doit passer par `/paginate`.

`POST /list` et `POST /export` lisent `pagination.sort` et rendent donc un ordre
déterministe, avec les mêmes contrôles que `/paginate`.

## 7. Sécuriser les filtres

Un JSON libre exposé au client est une surface d'attaque. `FilterPolicy` borne ce que
le client peut demander.

```java
@Override
protected FilterPolicy getFilterPolicy() {
    return FilterPolicy.builder(getFilterableFields())
            .allowedOperators(SearchOperator.EQUALS,
                              SearchOperator.IN,
                              SearchOperator.LIKE)
            .maxDepth(3)
            .maxConditions(20)
            .maxGroups(5)
            .maxValues(50)
            .build();
}
```

| Réglage | Défaut | Rôle |
| --- | --- | --- |
| `allowedFields` | champs filtrables | colonnes accessibles |
| `allowedOperators` | tous | opérations autorisées |
| `maxDepth` | 5 | imbrication des groupes |
| `maxConditions` | 50 | conditions totales |
| `maxGroups` | 20 | groupes totaux |
| `maxValues` | 100 | taille d'un `in` |

La politique est validée **avant** toute construction de requête : un filtre interdit ne
déclenche jamais d'accès base.

## 8. Règles métier côté service

Les règles que le client ne doit pas pouvoir retirer (tenant, soft-delete, activation…)
se composent en Java, pas en JSON :

```java
users.paginate(group -> group
                .eq("tenantId", currentTenantId())
                .isNull("deletedAt")
                .orGroup()
                    .contains("name", "ada")
                    .contains("email", "ada")
                .end(),
        CustomPageRequest.builder().page(0).size(20).build());
```

Le DSL `GroupBuilder` couvre les mêmes opérateurs que le JSON : `eq`, `ne`, `like`,
`contains`, `startsWith`, `endsWith`, `notLike`, `gt`, `gte`, `lt`, `lte`, `between`,
`in`, `notIn`, `isNull`, `isNotNull`, plus `andGroup()`, `orGroup()` et `end()`.

Les critères métier doivent être composés **avant** ceux du client, ou ajoutés dans une
surcharge de service — jamais dépendre du JSON pour un contrôle d'accès.

`paginate` accepte aussi un `Pageable` brut si vous construisez la pagination vous-même.

### Hooks de cycle de vie

```java
@Override
protected Mono<Void> beforeCreate(UserDto dto) {
    return Mono.just(dto)
            .flatMap(value -> usersRepository.existsByEmail(value.getEmail())
                    .flatMap(exists -> exists
                            ? Mono.error(new IllegalStateException("Email déjà utilisé"))
                            : Mono.empty()));
}
```

`beforeCreate`, `afterCreate`, `beforeUpdate`, `afterUpdate`, `beforeDelete`,
`afterDelete`, `afterFetch`, `afterFetchList`. Renvoyez `Mono.empty()` par défaut, ou
`Mono.error(...)` pour refuser l'opération.

## 9. Export Excel

```java
public UserService(UserRepository repository, UserMapper mapper,
                   GenericSpecificationBuilder specifications,
                   R2dbcEntityTemplate template) {
    super(repository, mapper, specifications,
          new PoiExporter<>(UserDto.class),
          template, User.class);
}
```

Forme complète :

```java
new PoiExporter<>(UserDto.class, "Users", true, 5_000, false);
//      classe      feuille  streamé  max  champs non annotés
```

Colonnes :

```java
public class UserDto {
    @ExcelColumn(name = "Nom", order = 1)
    private String name;

    @ExcelColumn(name = "Statut", order = 2)
    private String status;
}
```

Points utiles :

- sans `@ExcelColumn`, rien n'est exporté — activez `includeUnannotatedFields` si vous
  préférez l'inverse ;
- les valeurs textuelles sont écrites comme des chaînes littérales : une cellule
  commençant par `=` n'est jamais interprétée comme une formule ;
- les `BigDecimal` sortent en texte pour ne pas perdre de précision ;
- la génération tourne sur `boundedElastic` et ne bloque donc pas le thread événementiel ;
- limite par défaut : 10 000 lignes (`400 EXPORT_LIMIT_EXCEEDED`) ;
- sans exporteur : `501 EXPORT_NOT_CONFIGURED`.

## 10. Erreurs

Toutes les erreurs du starter sont des `ProblemDetail` (RFC 7807) enrichis de `code` et
`timestamp` :

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "Le champ de tri n'est pas autorisé : secret",
  "instance": "/api/users",
  "code": "INVALID_QUERY",
  "timestamp": "2026-01-01T00:00:00Z"
}
```

| Code | HTTP | Déclencheur |
| --- | --- | --- |
| `RESOURCE_NOT_FOUND` | 404 | `GET/PUT/DELETE /{id}` sur un id absent |
| `INVALID_QUERY` | 400 | filtre, tri, page, critère R2DBC rejeté |
| `VALIDATION_ERROR` | 400 | Bean Validation, avec le détail par champ |
| `INVALID_REQUEST` | 400 | corps JSON illisible, type de paramètre invalide |
| `LIST_LIMIT_EXCEEDED` | 400 | `/list` au-delà du plafond |
| `EXPORT_LIMIT_EXCEEDED` | 400 | export au-delà du plafond |
| `EXPORT_NOT_CONFIGURED` | 501 | `/export` sans exporteur |
| `EXPORT_FAILED` | 500 | échec de génération du fichier |

Les erreurs de validation détaillent le champ fautif :

```json
{
  "code": "VALIDATION_ERROR",
  "errors": [ { "field": "pagination.size", "message": "doit être <= 100" } ]
}
```

Le starter ne capture pas `Exception` : une panne inattendue reste une 500 standard de
Spring, ce qui évite de masquer un 401 ou un 404 de routage. Pour une enveloppe uniforme,
déclarez votre propre `@RestControllerAdvice` — il sera pris en compte pour les types que
le starter ne gère pas.

`GenericErrorHandler` est priorisé au plus bas (`Ordered.LOWEST_PRECEDENCE`) : votre advice
est donc consulté **avant** lui et peut rediriger les exceptions du starter. Le advice du
starter ne sert que de filet quand rien d'autre ne les traite.

## 11. Auto-configuration

Le starter enregistre deux beans, tous deux conditionnels :

| Bean | Condition |
| --- | --- |
| `GenericSpecificationBuilder` | toujours |
| `GenericErrorHandler` | application WebFlux uniquement |

Exposer un bean du même type désactive le bean du starter — c'est le moyen prévu de
remplacer la politique d'erreurs ou le constructeur de critères.

## 12. Publier une version

```bash
./mvnw clean verify
./mvnw -Prelease deploy
```

Le profil `release` attache les sources, le javadoc, la signature GPG et la publication
Maven Central. Voir [gpg-migration.md](gpg-migration.md) pour déplacer une clé GPG d'une
machine à l'autre.
