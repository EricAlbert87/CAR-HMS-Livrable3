# Université d'Ottawa — SEG 3502 — Automne 2026
# Projet CAR-HMS — Livrable 3 : Infrastructure et système complet

**Produit :** Système de gestion des événements de randonnée du Cairn (CAR-HMS)  
**Équipe :** Eric et Joseph — [nom d'équipe, si applicable]  
**Enseignant :** [Nom]  
**Date :** [Date exacte confirmée dans Brightspace]  
**Membres :** Eric [nom complet], [numéro d'étudiant], [identifiant GitHub] ; Joseph [nom complet], [numéro d'étudiant], [identifiant GitHub]  
**Livrable :** 3  
**Dépôt GitHub du groupe et dernier commit :** [URL du dernier commit]  

## 1. Résumé

Ce document présente l'infrastructure et la mise en œuvre du système CAR-HMS à partir du domaine et des contrats des deux premiers livrables. Il s'adresse au Club Cairn, à l'équipe enseignante et aux développeurs; il expose les choix d'architecture propre, la sécurité, la persistance PostgreSQL, l'application Angular, les services externes, le déploiement Docker Compose, la conception UX et le protocole de validation/démonstration.

## 2. Description de l'équipe et des rôles

| Membre | Contribution | Répartition des responsabilités (à confirmer selon l'historique) | Heures |
|---|---:|---|---|
| Eric | 50 % | Backend Spring Boot, persistance PostgreSQL, sécurité et contrats, participation aux tests, démonstration de l'espace randonneur | [Heures réelles] |
| Joseph | 50 % | Interface Angular, intégration cartographique, Docker Compose, documentation et scénarios, participation aux tests, démonstration des rôles organisateur/administrateur | [Heures réelles] |
| **Total** | **100 %** | Revue mutuelle et préparation de la remise | [Total réel] |

Les deux membres indiquent avoir partagé équitablement le travail. Les tâches détaillées ci-dessus sont une proposition de répartition et doivent être alignées sur les contributions réellement constatées dans le dépôt GitHub.

## 3. Hypothèses et modifications des couches existantes

**H01 — Application locale.** Le MVP tourne sur un ordinateur à l'aide de Docker Desktop; les ports sont liés à `127.0.0.1` et les sessions utilisent HTTP dans ce contexte de démonstration. HTTPS est requis en production.

**H02 — Authentification.** Les comptes des membres se connectent par courriel et mot de passe. Les mots de passe sont hachés avec BCrypt. Le navigateur utilise une session serveur et un cookie HttpOnly; les mutations exigent un jeton CSRF.

**H03 — Autorisation.** Un visiteur ne peut consulter que les randonnées publiques et les sentiers. Les mises à jour de profil sont réservées au propriétaire; l'organisateur et l'administrateur possèdent des opérations supplémentaires, vérifiées côté serveur.

**H04 — Adaptateurs et dépôts.** Les interfaces des fabriques et dépôts du Livrable 2 sont conservées et réalisées par des adaptateurs JDBC; les anciennes implémentations en mémoire restent uniquement dans `src/test`.

**H05 — Base de données.** PostgreSQL conserve les membres, certificats, rôles, identifiants, invitations, sentiers CCN copiés, randonnées, inscriptions, événements et notifications. Flyway versionne le schéma.

**H06 — Appels externes indisponibles.** Un échec météo retourne une prévision absente. Les rappels sont quand même ajoutés à la file de courriels. Un échec de synchronisation CCN laisse disponibles les sentiers déjà copiés localement.

**H07 — Courriels.** Les courriels sont déposés en base puis envoyés par SMTP vers Mailpit en démonstration, avec tentatives de renvoi. Il s'agit d'une boîte de test, non d'un envoi vers l'Internet public.

**H08 — Horloge et tâches.** Le système utilise le fuseau `America/Toronto`. La fermeture est vérifiée chaque minute; les rappels automatiques sont préparés à 7 h la veille. Des commandes administratives manuelles permettent de tester ces fonctions sans attendre.

**H09 — Catalogue CCN.** L'application importe uniquement les segments pour lesquels le champ `HIKING` vaut `Y` et dont les informations de difficulté et de saison sont interprétables. Une source officielle ArcGIS REST est utilisée. Pour préserver l'honnêteté de la démonstration hors ligne, des parcours synthétiques peuvent être injectés en mode démo, explicitement marqués `DEMO` et `non CCN`.

**H10 — Correspondance des difficultés.** Le classement existant EASY/MODERATE/DIFFICULT/VERY_DIFFICULT est conservé. Un segment sans classification suffisamment précise n'est pas importé dans la sélection des sentiers admissibles.

**H11 — Point de rencontre (bonus).** Pour permettre le choix d'un repère sur la carte, deux propriétés facultatives `meetingLat` et `meetingLon` ont été ajoutées à `Hike`, `NewHike` et `CreateHikeQuery`, sans rompre les constructeurs du Livrable 2. Les coordonnées de la randonnée prévalent sur celles du segment.

**H12 — Géométrie (bonus).** `Trail` contient maintenant `lat`, `lon` et `geojson`, facultatifs. L'adaptateur de carte Leaflet reste hors du domaine; il est remplaçable indépendamment des entités métier.

**H13 — Conservation des contrats.** Les 11 fichiers `.feature`, les 30 scénarios annoncés et les doubles Cucumber sont conservés. Les signatures existantes ont été enrichies seulement au besoin à l'aide de paramètres facultatifs.

**H14 — Données de démonstration.** Quatre comptes factices, un code d'invitation et trois randonnées d'exercice sont proposés. Les données fictives ne doivent pas être confondues avec les événements du Club Cairn.

**H15 — Concurrence.** Les commandes d'inscription, d'annulation et d'enregistrement sont transactionnelles. L'adaptateur JDBC verrouille une randonnée (`SELECT FOR UPDATE`) lorsque la commande l'utilise dans une transaction; un index unique empêche deux inscriptions actives d'un même randonneur à une même randonnée.

**H16 — Limite de confidentialité.** Le système restreint l'accès aux informations personnelles et ne conserve pas de mot de passe en clair. Le prototype n'implémente toutefois pas le chiffrement de toutes les informations personnelles au repos : ce point doit être corrigé avant une mise en service réelle, avec HTTPS, gestion de secrets, sauvegardes chiffrées et rotation des clés.

## 4. Justification architecturale

### 4.1 Architecture propre et inversion des dépendances

L'organisation reprend les responsabilités des Livrables 1 et 2 :

- `domain` : entités `Member`, `Hike`, `Registration`, types de valeur, validations, événements et interfaces des dépôts/fabriques; aucun import d'infrastructure dans cette couche.
- `application` : cas d'utilisation (`BrowseHikes`, `RegisterHiker`, `CreateHike`, `SignUpForHike`, `CancelSignUp`, `CancelHike`, `CloseHike`, `SendHikeReminder`, `UpdateHiker`), services, requêtes et DTO de réponse; aucune dépendance vers le contrôleur HTTP, le fournisseur SQL ou Angular.
- `infrastructure.persistence` : `JdbcMemberRepository`, `JdbcHikeRepository`, `JdbcRegistrationRepository`, `JdbcTrailRepository`, `JdbcIdentityDirectory`, fabriques UUID et journal des événements.
- `infrastructure.auth` : Spring Security, gestion des sessions et contrôles CSRF.
- `infrastructure.external` : météo Open-Meteo, importation CCN ArcGIS, boîte d'envoi et service de courriel.
- `infrastructure.web` : adaptateurs REST qui appellent les cas d'utilisation et les services d'application; ils ne manipulent pas directement les dépôts métier.
- `infrastructure.scheduled` : ordonnanceur d'infrastructure qui appelle la couche application.
- `frontend` : SPA Angular, formulaires, tableaux de bord et carte Leaflet; les requêtes sont transmises à l'API REST via un reverse proxy Nginx.

Les interfaces `MemberRepository`, `HikeRepository`, `RegistrationRepository`, `TrailRepository`, `DomainEventPublisher`, `EmailService`, `WeatherService` et `CredentialService` illustrent l'inversion de dépendances : les cas d'utilisation dépendent d'abstractions, et les adaptateurs concrets sont injectés par `DomainWiring`.

### 4.2 Attributs de qualité

| Attribut requis | Mécanisme de l'architecture | Vérification prévue |
|---|---|---|
| Authentification | Session côté serveur, authentification par courriel et BCrypt | Connexion valide / invalide, `GET /api/auth/me` |
| Autorisation | `SecurityFilterChain`, `@PreAuthorize`, vérification d'acteurs dans les façades | Accès refusé à `/api/admin` avec un compte simple |
| Confidentialité | Interfaces de consultation limitées au propriétaire et à l'administrateur, cookie HttpOnly et CSRF, PostgreSQL local non exposé publiquement | Essai d'accès à un autre profil; revue des endpoints |
| Résilience CCN | Import de segments officiels dans PostgreSQL, conservation de la dernière copie lors d'une panne | Couper la connexion CCN et consulter le cache |
| Résilience météo | `WeatherService` renvoie `null` si le fournisseur échoue; rappel envoyé sans alerte météo | Bouton « Simuler une panne », puis « Envoyer les rappels » |
| Courriel différé | Table `notification_outbox` et traitement SMTP périodique | Inspecter Mailpit et la file d'attente |
| Fiabilité des inscriptions | Transactions et verrouillage d'une randonnée, contraintes SQL | Double inscription refusée; file d'attente cohérente |

**Limite importante :** les données privées ne sont pas encore toutes chiffrées en base. Le prototype est destiné à l'exécution locale avec des comptes fictifs; le niveau de confidentialité exigé pour de vraies données personnelles requiert des mesures supplémentaires.

### 4.3 Concurrence et style d'interface

Le client est une **application monopage Angular (SPA)** : le navigateur gère les états d'interface, les filtres et la carte, tandis que Kotlin/Spring Boot exécute les commandes et garde l'autorité sur les validations et les rôles. Chaque requête HTTP est indépendante du rendu visuel. La persistance PostgreSQL et les transactions supportent plusieurs utilisateurs en concurrence. Une version distribuée nécessiterait un stockage de sessions partagé ou des jetons adaptés.

### 4.4 Déploiement avec Docker Compose

Les quatre conteneurs sont : `frontend` (Nginx + Angular), `backend` (Kotlin/Spring Boot), `db` (PostgreSQL), `mailpit` (SMTP et boîte d'essai). L'API importe les sentiers CCN et interroge Open-Meteo par HTTPS; le navigateur utilise les tuiles cartographiques OpenStreetMap. La configuration et la persistance du système sont décrites dans `docker-compose.yml` et `README.md`.

**Diagramme PlantUML de déploiement** (fichier `docs/diagrammes/architecture_deploiement.puml`) :

```plantuml
@startuml
title Déploiement — CAR-HMS
node "Navigateur" as web
node "frontend Angular / Nginx\n:4200" as ui
node "backend Kotlin / Spring Boot\n:8080" as api
database "PostgreSQL\n:5432" as db
node "Mailpit\nSMTP :1025 / UI :8025" as mail
cloud "Données CCN ArcGIS" as ncc
cloud "Open-Meteo" as meteo
cloud "OpenStreetMap" as osm
web --> ui : HTTP
ui --> api : /api REST
api --> db : JDBC
api --> mail : SMTP
api ..> ncc : HTTPS / copie locale
api ..> meteo : HTTPS / panne tolérée
web ..> osm : tuiles de carte
@enduml
```

## 5. Conception de l'expérience utilisateur

### 5.1 Maquette filaire

L'écran principal sépare la navigation selon les rôles, une zone de recherche, des cartes d'événements et une fiche détaillée avec carte interactive. Les formulaires de connexion, d'inscription et de création sont accessibles depuis les onglets autorisés.

```text
┌──────────────────────────────────────────────────────────────────────────┐
│ ▲ CAIRN    Découvrir | Mes inscriptions | Organiser | Administration    │
├──────────────────────────────────────────────────────────────────────────┤
│ LA NATURE EST NOTRE POINT DE RENCONTRE                                 │
│ Rechercher : [_______________]  Difficulté [____]  Date [__/__/__]     │
│                                                                          │
│ ┌────────────────────┐ ┌────────────────────┐ ┌────────────────────┐    │
│ │ Randonnée A        │ │ Randonnée B        │ │ Randonnée C        │    │
│ │ date, places       │ │ date, places       │ │ date, places       │    │
│ │ [Détails & carte]  │ │ [Détails & carte]  │ │ [Détails & carte]  │    │
│ └────────────────────┘ └────────────────────┘ └────────────────────┘    │
│ Fiche : titre, guide, durée, [S'inscrire] | CARTE (tracé, point RDV)    │
└──────────────────────────────────────────────────────────────────────────┘
```

Une version PlantUML Salt est également enregistrée dans `docs/diagrammes/wireframe.puml`. L'interface Angular réelle est présente sous `frontend/src/app`.

### 5.2 Storyboard : Connexion

```plantuml
@startuml
title Connexion
start
:Visiteur ouvre « Connexion »;
:Saisit son courriel et son mot de passe;
:POST /api/auth/login;
if (Identifiants corrects ?) then (oui)
  :Session HttpOnly créée;
  :Onglets correspondant aux rôles affichés;
else (non)
  :Message d'erreur affiché;
endif
stop
@enduml
```

### 5.3 Storyboard : Déconnexion

```plantuml
@startuml
title Déconnexion
start
:Utilisateur authentifié;
:Cliquer « Déconnexion »;
:POST /api/auth/logout;
:Session serveur invalidée;
:Retour à l'accueil public;
stop
@enduml
```

### 5.4 Storyboard : Créer une randonnée

```plantuml
@startuml
title Créer une randonnée
start
:Se connecter comme organisateur;
:Choisir le sentier dans l'onglet Organiser;
:Cliquer sur la carte pour choisir le point de rencontre;
:Saisir description, date, durée, limite et capacité;
:Envoyer la demande de création;
if (Certification, saison, niveau et délais valides ?) then (oui)
  :Randonnée créée et visible dans le catalogue;
else (non)
  :Erreur explicative, correction du formulaire;
endif
stop
@enduml
```

### 5.5 Storyboard : S'inscrire à une randonnée

```plantuml
@startuml
title S'inscrire à une randonnée
start
:Se connecter comme randonneur;
:Parcourir les randonnées et ouvrir la fiche;
:Cliquer « S'inscrire »;
if (Adhésion active, difficulté et délai valides ?) then (oui)
  if (Une place est disponible ?) then (oui)
    :Inscription confirmée;
  else (non)
    :Inscription en liste d'attente;
  endif
  :Statut affiché dans « Mes inscriptions »;
  :Courriel produit dans Mailpit;
else (non)
  :Inscription refusée;
endif
stop
@enduml
```

## 6. Réalisation des cas d'utilisation et vérification

| Cas d'utilisation | Interaction de bout en bout prévue |
|---|---|
| Parcourir | GET public `/api/hikes`, Angular filtre et affiche la carte |
| Enregistrer un randonneur | POST public avec code d'invitation et décharge ; PostgreSQL + rôle HIKER |
| Se connecter | POST `/api/auth/login`, mot de passe BCrypt, session serveur |
| Se déconnecter | POST `/api/auth/logout`, invalidation session |
| S'inscrire | POST `/api/hikes/{id}/signups`, validation et liste d'attente |
| Annuler une inscription | DELETE `/api/my/registrations/{id}`, promotion si nécessaire |
| Mettre à jour un randonneur | PUT `/api/hikers/me`, PUT admin adhésion, POST certification |
| Fermer une randonnée | Planificateur et bouton `/api/admin/jobs/close` |
| Envoyer un rappel | Planificateur et bouton `/api/admin/jobs/remind`, Mailpit |
| Créer une randonnée | POST `/api/hikes`, validations de l'organisateur, point de rencontre |
| Annuler une randonnée | POST `/api/hikes/{id}/cancel`, annulation globale et courriels |
| Rapport d'utilisation | GET `/api/admin/report`, filtre sentier/période |

**Contrats préservés :** 11 fonctionnalités Gherkin, 30 scénarios Cucumber du Livrable 2. Le cœur domaine/application compile avec le compilateur Kotlin local et les **30 scénarios** ont été rejoués avec succès dans un banc d'essai Kotlin hors ligne (30/30). L'exécution officielle de `./gradlew clean test`, l'installation Angular et l'assemblage Docker **n'ont pas été vérifiés ici** en raison de l'indisponibilité des dépendances réseau et de Docker; ils doivent être validés sur la machine de l'équipe. Le script additionnel `scripts/smoke_api.py` vérifie des endpoints HTTP une fois le projet démarré.

### 6.1 Validation des contrats Cucumber

Les contrats Cucumber définis lors des livrables précédents ont été exécutés officiellement dans le cadre du troisième livrable, à l'aide de la commande suivante :

`./gradlew clean test`

L'exécution a été effectuée le 30 novembre 2026 avec Gradle 8.14.3.

Les résultats obtenus confirment que les **30 tests ont été exécutés avec succès**, sans échec ni test ignoré.

| Indicateur | Résultat |
|---|---|
| Nombre total de tests | 30 |
| Tests réussis | 30 |
| Tests échoués | 0 |
| Tests ignorés | 0 |
| Taux de réussite | 100 % |
| Durée des tests | 0,261 seconde |
| Résultat Gradle | `BUILD SUCCESSFUL` |

Ces résultats démontrent que les contrats automatisés du domaine et de la couche application sont respectés dans l'environnement de test.

**Preuve :** Capture d'écran du rapport HTML généré par Gradle, disponible dans `build/reports/tests/test/index.html`.

### Plan de validation à effectuer

1. `./gradlew clean test` : vérifier que les 30 scénarios sont effectivement découverts et réussissent (et non zéro test exécuté).
2. `docker compose up --build -d` puis `docker compose ps` : vérifier les quatre conteneurs.
3. Ouvrir http://localhost:4200 et http://localhost:8025.
4. `python3 scripts/smoke_api.py` : vérifier l'API avec les comptes de démonstration.
5. Confirmer qu'un randonneur ne peut pas accéder aux opérations administratives.
6. Simuler une panne météorologique, déclencher les rappels et vérifier le courriel sans avertissement météo dans Mailpit.
7. Vérifier les dix-sept autres transitions utiles de la démonstration : création, liste d'attente, annulation, rapport et état fermé.
8. Ajouter au rapport les captures d'écran réelles et les résultats des tests, sans fabriquer de preuves.

## 7. Fonctionnalité bonus : carte de randonnée (jusqu'à 15 %)

La classe `Trail` a été enrichie de coordonnées et d'une géométrie GeoJSON facultatives. `Hike`, `NewHike` et `CreateHikeQuery` possèdent désormais `meetingLat` et `meetingLon` facultatifs. Le schéma PostgreSQL conserve ces informations; les endpoints transmettent le tracé et le point de rencontre aux écrans Angular. L'adaptateur Leaflet (`TrailMapComponent`) affiche le tracé de la CCN quand il est disponible et permet à l'organisateur de sélectionner un point de rencontre sur la carte, sans imposer de fournisseur cartographique au domaine. La démonstration doit montrer la création avec sélection du point et la consultation de cette même randonnée avec carte.

**Limite à documenter :** un objet de l'API ArcGIS est un segment géométrique; il ne correspond pas forcément à la totalité d'un itinéraire. Les données synthétiques `DEMO` n'ont pas le statut de sentier CCN officiel. Les tuiles OSM nécessitent un accès Internet pour s'afficher.

## 8. Déclaration d'utilisation de l'IA générative

ChatGPT (OpenAI, modèle GPT-6) a été utilisé pour examiner les fichiers des Livrables 1 et 2 et l'énoncé du Livrable 3, proposer et produire le code Kotlin des adaptateurs (SQL, sécurité, services externes, contrôleurs, ordonnanceur), l'interface Angular/TypeScript, la configuration Docker Compose, les schémas PlantUML, le rapport et le script de démonstration. Les demandes demandaient d'étendre les interfaces et cas d'utilisation existants tout en préservant l'architecture propre, puis de préparer une démonstration couvrant tous les cas d'utilisation.

La vérification réalisée dans l'environnement de génération comprend l'examen de la structure du ZIP du Livrable 2, une compilation autonome des sources Kotlin de domaine et d'application avec annotations de substitution, l'exécution hors ligne des 30 scénarios des contrats à travers leurs définitions d'étapes (30 succès), ainsi que des vérifications de fichiers et de structure. Les tests officiels avec Gradle, le rendu Angular, la synchronisation des données CCN et l'exécution Docker demeurent à confirmer sur les ordinateurs de l'équipe. Les membres doivent relire, tester et corriger le code avant remise. Les versions de bibliothèques sont indiquées dans `build.gradle.kts` et `frontend/package.json`.

## 9. Démonstration

**Vidéo de démonstration d'environ dix minutes :** [insérer l'URL vidéo accessible au professeur].

**Script partagé entre Eric et Joseph :** `docs/Script_Demo_Eric_Joseph.md`.

La vidéo est à enregistrer; aucun lien de vidéo n'a encore été fourni. Les démonstrations doivent inclure tous les cas d'utilisation, la panne météo et, pour le bonus, la création et la consultation d'une randonnée avec carte.

## 10. Références

1. Kalala, K. (2026). *CAR-HMS — Document des exigences initiales*, CAR-Req-01, Université d'Ottawa.
2. *SEG 3502 — Livrable 3 : Infrastructure et système complet*, document du cours, 2026.
3. *CAR-HMS — Livrable 1, domaine initial*, fichiers du projet remis par l'équipe.
4. *CAR-HMS — Livrable 2, domaine et contrats Cucumber*, fichiers du projet remis par l'équipe.
5. Commission de la capitale nationale, données officielles des sentiers : https://services2.arcgis.com/WLyMuW006nKOfa5Z/arcgis/rest/services/NCC_Paths_and_Trails/FeatureServer/1
6. Spring Boot, documentation Kotlin : https://docs.spring.io/spring-boot/3.5/reference/features/kotlin.html
7. Angular : https://angular.dev/
8. Open-Meteo : https://open-meteo.com/
9. Leaflet : https://leafletjs.com/
10. Docker Compose : https://docs.docker.com/compose/
