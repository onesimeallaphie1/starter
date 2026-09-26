# Migration de clé GPG entre machines

Procédure pour transférer une clé GPG existante (utilisée pour signer les artifacts Maven avant publication sur Central Portal) d'une machine source vers une nouvelle machine.

⚠️ **`private.asc` contient la clé privée** — même protégée par passphrase, ne la transite jamais par un canal non chiffré public (email, Slack, repo Git, etc.). Utilise une clé USB, SCP, ou un partage cloud chiffré, puis supprime le fichier après import.

## 1. Récupérer l'ID de la clé sur la machine source

```bash
gpg --list-secret-keys --keyid-format LONG
```

Repère le `KEY_ID` dans la sortie, sur la ligne `sec` :
```
sec   rsa4096/ABCD1234EFGH5678 2026-01-01 [SC]
```

## 2. Exporter la clé

```bash
gpg --export-secret-keys --armor TON_KEY_ID > private.asc
gpg --export --armor TON_KEY_ID > public.asc
gpg --export-ownertrust > trust.txt
```

Transfère les 3 fichiers vers la machine cible.

## 3. Importer sur la machine cible

```bash
gpg --import private.asc
gpg --import public.asc
gpg --import-ownertrust trust.txt
```

## 4. Vérifier que l'import a fonctionné

```bash
gpg --list-secret-keys --keyid-format LONG
```

Le `KEY_ID` doit être identique à celui de la machine source.

## 5. Fixer le trust level

Après un import, la clé est souvent marquée `unknown` trust — à corriger sinon certains outils refusent de l'utiliser silencieusement.

```bash
gpg --edit-key TON_KEY_ID
```

Dans le prompt interactif :
```
gpg> trust
```
Choisis `5` (`ultimate`), puis :
```
gpg> save
```

## 6. Tester la signature

```bash
echo "test" | gpg --clearsign
```

Si la passphrase est demandée et que la sortie contient un bloc `-----BEGIN PGP SIGNED MESSAGE-----`, la clé est opérationnelle.

## 7. Nettoyer

```bash
rm private.asc public.asc trust.txt
```

À faire sur les deux machines (source et cible) une fois la migration confirmée.

## Notes

- Pas besoin de republier la clé publique sur un keyserver (`keyserver.ubuntu.com`) si elle y est déjà — l'export/import ne change pas le `KEY_ID`.
- Si `gpg-agent` ne cache pas la passphrase pendant `mvn clean deploy -Prelease`, ajoute `--pinentry-mode loopback` à la config du `maven-gpg-plugin` et la passphrase dans `~/.m2/settings.xml`.
