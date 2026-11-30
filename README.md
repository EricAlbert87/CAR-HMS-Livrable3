# CAR-HMS — SEG 3502 — Livrables 1, 2 et 3

Application Web universitaire en français : Angular/TypeScript + Kotlin/Spring Boot + PostgreSQL + Mailpit, gérée par Docker Compose.

## Démarrage sur Mac (Docker Desktop)

1. Installer et démarrer **Docker Desktop** (Docker Compose inclus).
2. Dans le Terminal, ouvrir la racine du projet (où se trouve `docker-compose.yml`).
3. Facultatif : `cp .env.example .env` et modifier le mot de passe **avant** la première utilisation.
4. Exécuter **`docker compose up --build -d`**.
5. Vérifier **`docker compose ps`** puis **`docker compose logs -f backend`**.
6. Ouvrir **http://localhost:4200** (interface Angular), **http://localhost:8025** (courriels de test Mailpit).
7. API : **http://localhost:8080/api/hikes**. Les données restent dans un volume PostgreSQL.
8. Arrêter : `docker compose down`. Pour réinitialiser **toutes les données** : `docker compose down -v` (destructif).

> L'import CCN est tenté au démarrage. Si la CCN est indisponible, des parcours **explicitement étiquetés DEMO — non CCN** peuvent être ajoutés pour démontrer les fonctions sans prétendre qu'il s'agit de vrais sentiers. Pour une application utilisant exclusivement le catalogue officiel, régler `DEMO_FALLBACK_TRAILS=false` et synchroniser lorsque l'API est disponible. Les chemins de carte DEMO sont synthétiques. Dans le catalogue CCN réel, chaque enregistrement géographique importé est un **segment** et ne constitue pas nécessairement un itinéraire de randonnée complet.

## Comptes fournis pour la démonstration (DEMO_SEED=true)

| Rôle | Courriel | Mot de passe par défaut |
|---|---|---|
| Administrateur | `admin@cairn.local` | `Demo2026!ChangeMe` |
| Organisateur certifié | `organisateur@cairn.local` | `Demo2026!ChangeMe` |
| Randonneur | `randonneur@cairn.local` | `Demo2026!ChangeMe` |
| Second randonneur | `attente@cairn.local` | `Demo2026!ChangeMe` |

**Code d'invitation inutilisé :** `CAIRN-INVITATION-2026`. Les comptes fictifs possèdent des coordonnées inventées.
Pour remplacer ces informations, utiliser les variables `DEMO_PASSWORD`, `SEED_CODE`, `DEMO_SEED` et `DB_PASSWORD` dans `.env` **avant la première exécution**. Modifier `DEMO_PASSWORD` après avoir déjà créé la base ne modifie pas les hashes existants. Ne pas exposer ces comptes ni l'application HTTP sur Internet.

## Comptes et fonctionnalités

- **Visiteur** : consulter la liste des randonnées ouvertes ou complètes, carte du sentier et filtre.
- **Membre** : enregistrer un compte avec invitation, se connecter, mettre à jour son profil, s'inscrire, gérer la liste d'attente et annuler une inscription.
- **Organisateur** : créer une randonnée sur un sentier connu, définir le point de rencontre sur la carte, annuler ses randonnées.
- **Administrateur** : statuts d'adhésion, certifications, invitations, rapports, import CCN, tâches planifiées, simulation de panne météo et état des courriels.
- **Infrastructure** : authentification par session HTTP (cookie HttpOnly, CSRF), mots de passe BCrypt, PostgreSQL avec Flyway, notifications en file PostgreSQL et livraison SMTP vers Mailpit, synchronisation CCN avec copie locale, Open-Meteo avec repli.

## Déclenchement immédiat des commandes normalement planifiées

1. Connectez-vous avec `admin@cairn.local`.
2. Cliquez sur **Administration > Déclencher maintenant** (fermeture). Une randonnée « Randonnée à fermer (simulation) » possède une date limite déjà atteinte.
3. Cliquez sur **Administration > Envoyer les rappels**. Le système cherche les randonnées du lendemain; les notifications sont stockées dans l'outbox puis livrées à Mailpit.
4. Test de panne météo : cliquez sur **Simuler une panne**, puis **Envoyer les rappels**. Les courriels partent **sans avertissement météo**. Cliquez sur **Réactiver la météo** ensuite.
5. Ouvrez **http://localhost:8025** pour consulter les messages. Le planificateur réel ferme les randonnées chaque minute et exécute les rappels à **07 h heure d'Ottawa**, une seule fois par randonnée grâce à `reminder_runs`. Les déclenchements manuels peuvent volontairement produire des rappels répétés pour la démonstration.

## Tests

**Contrats du livrable 2 conservés :** `./gradlew clean test` (11 fonctionnalités / 30 scénarios annoncés par les fichiers). Cette suite ne dépend pas d'une base de données opérationnelle; elle utilise les doubles des sources de test.

Contrôle HTTP additionnel après `docker compose up --build -d` : `python3 scripts/smoke_api.py` (nécessite DEMO_SEED=true et le mot de passe par défaut ou `DEMO_PASSWORD` correspondant).

Les tests Cucumber, l'assemblage Angular et l'exécution Docker doivent être vérifiés sur la machine de l'équipe avant la remise; **ils n'ont pas été exécutés dans l'environnement de génération**, où les accès réseau aux registres de dépendances et Docker n'étaient pas disponibles.

## Développement local sans Docker pour Angular (backend PostgreSQL et Mailpit requis)

```bash
# Terminal 1 : PostgreSQL et Mailpit
# (démarrer les services Docker nécessaires)
docker compose up -d db mailpit
# Terminal 2 : Backend
./gradlew bootRun
# Terminal 3 : Frontend
cd frontend
npm install
npm start
```

Les commandes Angular proxyfient `/api` vers `http://localhost:8080`; l'URL publique du frontend reste http://localhost:4200.

## Structure et architecture

- `src/main/kotlin/.../domain` : domaines des livrables 1/2, indépendants des frameworks d'infrastructure.
- `src/main/kotlin/.../application` : DTO, interfaces, implémentations des cas d'utilisation et requêtes applicatives.
- `src/main/kotlin/.../infrastructure` : adaptation JDBC, sécurité Spring, SMTP, météo/CCN, API et déclenchement des tâches.
- `src/test` : Cucumber et doubles en mémoire des livrables précédents.
- `frontend` : Angular en français, carte Leaflet avec tuiles OSM.
- `docs/Livrable2.md` et `Rapport_Livrable1.md` : documents historiques conservés.
- `docs/Livrable3.md` : rapport du troisième livrable, `docs/Script_Demo_Eric_Joseph.md` : scénario vidéo.
- `docs/diagrammes` : PlantUML de déploiement, wireframe et storyboards.

## Confidentialité et limites du MVP

- HTTP local seulement, sans configuration HTTPS publique. **Ne pas déployer tel quel sur un serveur public**.
- Les mots de passe sont protégés par BCrypt, mais certaines données personnelles restent en clair dans PostgreSQL ; une version de production nécessite des contrôles de chiffrement au repos, sauvegardes protégées, gestion de secrets, HTTPS et rotation des clés.
- La copie CCN est volontairement limitée aux segments classifiés et parcourus par l'importateur; les périodes d'ouverture simplifiées de `TrailSeason` doivent être confrontées aux directives officielles pour un produit réel.
- Les annulations et inscriptions multi-agrégats utilisent des transactions dans les commandes annotées `@Transactional`; les tâches administratives manuelles sont réservées aux sessions administrateur.

## Références de données externes

- CCN : https://services2.arcgis.com/WLyMuW006nKOfa5Z/arcgis/rest/services/NCC_Paths_and_Trails/FeatureServer/1
- Open-Meteo : https://open-meteo.com/
- OpenStreetMap : https://www.openstreetmap.org/
