# Scénario de démonstration — CAR-HMS — SEG 3502 — Livrable 3

**Présentateurs : Eric et Joseph — durée visée : environ 10 minutes.**

## Préparation indispensable AVANT l'enregistrement

1. Dans Docker Desktop, vérifier que les conteneurs sont démarrés : `docker compose up --build -d`, puis `docker compose ps`.
2. Dans deux onglets du navigateur, ouvrir `http://localhost:4200` (application) et `http://localhost:8025` (Mailpit).
3. Confirmer la présence d'au moins deux sentiers `DEMO` ou d'un catalogue CCN synchronisé. Attention : signaler honnêtement si un sentier est synthétique. Si nécessaire, cliquez sur **Administration > Synchroniser la CCN**.
4. Confirmer l'existence des randonnées `Randonnée découverte`, `Randonnée avec liste d'attente` et `Randonnée à fermer (simulation)`. Pour réinitialiser les données de test, `docker compose down -v` puis `docker compose up --build -d` (cela efface toutes les données).
5. Préparer un **nouvel email de démonstration**, par exemple `eric.demo.2026@example.test`, et le code d'invitation `CAIRN-INVITATION-2026` (utilisable une seule fois). Éviter les vrais renseignements personnels.
6. Préparer les identifiants : `organisateur@cairn.local`, `admin@cairn.local`, mot de passe démo `Demo2026!ChangeMe`. Vérifier qu'ils fonctionnent avant la vidéo.
7. Régler la fenêtre du navigateur à 100 %, masquer les notifications et fermer les onglets personnels. La démonstration doit couvrir **les 12 cas d'utilisation** : parcourir, enregistrer, se connecter, se déconnecter, s'inscrire, annuler une inscription, mettre à jour un membre, fermer, envoyer un rappel, créer, annuler une randonnée et générer un rapport. Ajouter l'indisponibilité météo et la carte (bonus).

---

## PARTIE 1 — Eric (0:00 à 4:55)

### 0:00–0:35 — Introduction et consultation publique (CU « Parcourir »)

**À l'écran :** Accueil Angular, onglet « Découvrir », champ de recherche et cartes.

**Eric dit :**
> Bonjour, nous sommes Eric et Joseph. Aujourd'hui, nous vous présentons CAR-HMS, une application Web de gestion des randonnées développée en Angular, Kotlin et Spring Boot. Les données sont enregistrées dans PostgreSQL et l'application peut être démarrée avec Docker Compose. Un visiteur peut consulter les randonnées sans créer de compte.

**Actions :** rechercher une randonnée, filtrer la difficulté, ouvrir « Détails & carte », montrer le sentier et le point de rencontre. Si une entrée `DEMO` est affichée, préciser qu'il s'agit d'un parcours de démonstration non officiel.

### 0:35–1:35 — Enregistrer un randonneur et se connecter (CU « Enregistrer » et « Se connecter »)

**À l'écran :** « Connexion » → « Inscription ».

**Eric dit :**
> Un membre du club peut créer son compte uniquement avec un code d'invitation. Le formulaire demande ses coordonnées, son niveau, un contact d'urgence et l'acceptation de la décharge. Pour un mineur, l'autorisation du tuteur est également exigée.

**Actions :** créer un nouvel utilisateur fictif avec le code `CAIRN-INVITATION-2026`, niveau débutant, puis se connecter avec le nouveau compte.

**Eric ajoute :**
> Après la connexion, seules les fonctions du rôle randonneur sont disponibles. Les mots de passe sont stockés sous forme de hachages BCrypt.

### 1:35–2:05 — Modifier son profil (CU « Mettre à jour »)

**À l'écran :** « Mon profil ».

**Eric dit :**
> Le randonneur peut modifier ses propres informations sans pouvoir modifier celles des autres utilisateurs.

**Actions :** changer le téléphone fictif et enregistrer, montrer la confirmation.

### 2:05–3:15 — Inscription confirmée puis annulation (CU « S'inscrire » et « Annuler une inscription »)

**À l'écran :** « Découvrir » → `Randonnée découverte` → « S'inscrire ».

**Eric dit :**
> Nous sélectionnons une randonnée dont la difficulté est compatible avec notre niveau. Une place est disponible : l'inscription est confirmée et un courriel de confirmation est ajouté à la file d'envoi.

**Actions :** « Mes inscriptions » : montrer `CONFIRMED`, puis cliquer sur « Annuler mon inscription » et confirmer. Montrer `CANCELLED`.

### 3:15–4:20 — Liste d'attente et promotion future

**À l'écran :** « Découvrir » → `Randonnée avec liste d'attente`.

**Eric dit :**
> Cette randonnée a atteint sa capacité. Le système permet quand même de rejoindre la liste d'attente selon l'ordre d'arrivée. Lorsqu'un participant confirmé annule, le premier membre en attente est promu automatiquement.

**Actions :** cliquer « Rejoindre la liste d'attente », afficher « Mes inscriptions » avec le statut `WAITLISTED` et la position 1. Noter le titre pour Joseph.

### 4:20–4:55 — Déconnexion et transition (CU « Se déconnecter »)

**À l'écran :** « Déconnexion ».

**Eric dit :**
> Pour terminer mon parcours, je me déconnecte. Le serveur invalide la session et les menus privés disparaissent. Joseph va maintenant utiliser les comptes organisateur et administrateur pour montrer les autres fonctionnalités.

**Actions :** déconnexion, passer la parole à Joseph.

---

## PARTIE 2 — Joseph (4:55 à 10:00)

### 4:55–5:40 — Organisateur : promotion d'un membre en attente

**À l'écran :** Connexion avec `organisateur@cairn.local`.

**Joseph dit :**
> Je me connecte maintenant avec un organisateur certifié. Ce compte possède déjà la place confirmée de la randonnée complète. En annulant cette inscription, la première personne en attente prend automatiquement sa place.

**Actions :** « Mes inscriptions » → `Randonnée avec liste d'attente` → « Annuler mon inscription ». Ouvrir brièvement Mailpit pour montrer un courriel de promotion.

### 5:40–6:55 — Créer une randonnée et bonus carte (CU « Créer »)

**À l'écran :** « Organiser » → formulaire et carte.

**Joseph dit :**
> Un organisateur peut créer une randonnée uniquement avec une certification valide, un niveau adéquat et un sentier reconnu. Il doit définir une date de départ, une durée, une capacité et une date limite qui ne dépasse pas les quatorze jours précédant la randonnée. Pour le bonus, nous pouvons sélectionner le point de rencontre directement sur la carte.

**Actions :** choisir un sentier, placer un point sur la carte, créer une randonnée prévue demain (ou plus tard), avec une date limite dans l'heure qui vient, puis ouvrir la nouvelle randonnée dans « Découvrir » et montrer le point choisi et le tracé.

### 6:55–7:20 — Annuler une randonnée (CU « Annuler une randonnée »)

**À l'écran :** « Organiser » → « Mes randonnées organisées ».

**Joseph dit :**
> Si une randonnée doit être annulée avant son départ, l'organisateur précise obligatoirement un motif. Le système la marque annulée, annule ses inscriptions et prépare les courriels correspondants.

**Actions :** annuler la randonnée récemment créée en écrivant « Conditions non favorables — démonstration » ; montrer la confirmation.

### 7:20–7:40 — Accès administrateur

**À l'écran :** déconnecter le guide puis se connecter comme `admin@cairn.local`.

**Joseph dit :**
> Les fonctions administratives sont protégées par les rôles attribués au serveur, et ne sont pas accessibles à un simple randonneur.

### 7:40–8:20 — Mettre à jour l'adhésion et approuver un organisateur (CU « Mettre à jour »)

**À l'écran :** « Administration » → tableau des membres.

**Joseph dit :**
> Un administrateur peut modifier l'état d'une adhésion et approuver un nouveau chef de randonnée en enregistrant sa certification et le niveau maximal qu'il peut diriger.

**Actions :** sélectionner le nouveau membre créé par Eric, modifier brièvement son statut (puis le remettre à actif), cliquer « Approuver guide » et saisir un numéro de certificat fictif.

### 8:20–8:45 — Générer le rapport d'utilisation (CU « Rapport »)

**À l'écran :** carte « Rapport d'utilisation ».

**Joseph dit :**
> L'administrateur peut sélectionner un sentier et une période pour obtenir le nombre de randonnées, d'inscriptions confirmées et de randonnées annulées.

**Actions :** choisir le sentier utilisé pendant la démonstration, période couvrant le mois en cours, cliquer « Générer le rapport ».

### 8:45–9:10 — Fermer automatiquement une randonnée (CU « Fermer »)

**À l'écran :** « Administration » → « Fermeture automatique ».

**Joseph dit :**
> En fonctionnement normal, le système vérifie les échéances chaque minute. Pour la démonstration, nous pouvons déclencher cette vérification immédiatement. Une randonnée préparée possède déjà une date limite dépassée et devient fermée.

**Actions :** cliquer « Déclencher maintenant », expliquer que les nouvelles inscriptions et annulations sont alors interdites. Si la tâche a déjà été exécutée par l'ordonnanceur, montrer directement le statut fermé.

### 9:10–9:50 — Rappels et panne météo (CU « Envoyer un rappel » + qualité)

**À l'écran :** « Administration » → « Simuler une panne » → « Envoyer les rappels » → Mailpit.

**Joseph dit :**
> Le système consulte normalement les prévisions pour ajouter un avertissement lorsqu'il pleut ou neige. Nous simulons ici une panne du fournisseur météo. Les rappels sont quand même envoyés : seule l'information météorologique est omise. Les courriels sont visibles dans Mailpit, notre serveur SMTP de test.

**Actions :** activer la panne, déclencher les rappels, ouvrir Mailpit, afficher un message sans avertissement météo, puis réactiver le service.

### 9:50–10:00 — Conclusion

**Joseph dit :**
> CAR-HMS intègre donc les douze cas d'utilisation, les rôles, la persistance, les services externes et le déploiement Docker. Les contrats Cucumber du livrable précédent sont conservés pour la validation. Merci de votre attention.

---

## Liste de contrôle avant le montage

- La démonstration montre **les 12 cas d'utilisation**.
- La déconnexion est visible.
- La liste d'attente et la promotion sont montrées.
- Les contrôles organisateur/administrateur sont différenciés.
- La simulation de panne météo est visible et un rappel **sans météo** apparaît dans Mailpit.
- Le bonus carte montre à la fois le choix d'un point de rencontre et son affichage sur une fiche.
- Le son d'Eric et de Joseph est intelligible et aucun vrai mot de passe ou renseignement personnel n'est visible (les identifiants présentés sont explicitement fictifs).
- La vidéo est téléchargée sur un lien accessible au professeur et ajoutée dans `docs/Livrable3.md`.
- Les captures et résultats de tests indiqués dans le rapport proviennent d'une exécution réelle.
