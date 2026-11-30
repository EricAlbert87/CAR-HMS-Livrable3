# CAR-HMS Livrable 3 — Code complet, fichier par fichier

Cette copie accompagne le vrai projet et ne remplace pas sa structure.

## `Dockerfile.backend`

```text
FROM gradle:8.14.3-jdk21 AS build
WORKDIR /app
COPY build.gradle.kts settings.gradle.kts ./
COPY src ./src
RUN gradle bootJar --no-daemon
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]

```

## `Dockerfile.frontend`

```text
FROM node:22-alpine AS build
WORKDIR /app/frontend
COPY frontend/package.json frontend/angular.json frontend/tsconfig*.json ./
RUN npm install --no-audit --no-fund
COPY frontend/src ./src
COPY frontend/public ./public
RUN npm run build
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/frontend/dist/frontend/browser /usr/share/nginx/html
EXPOSE 80

```

## `build.gradle.kts`

```kotlin
plugins {
    kotlin("jvm") version "2.2.20"
    kotlin("plugin.spring") version "2.2.20"
    id("org.springframework.boot") version "3.5.6"
    id("io.spring.dependency-management") version "1.1.7"
}
group = "ca.uottawa.seg3502"
version = "0.3.0"
java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }
repositories { mavenCentral() }
dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("io.cucumber:cucumber-java:7.20.1")
    testImplementation("io.cucumber:cucumber-junit-platform-engine:7.20.1")
    testImplementation("org.junit.platform:junit-platform-suite:1.11.4")
}
tasks.test { useJUnitPlatform() }

```

## `docker-compose.yml`

```yaml
services:
  db:
    image: postgres:16-alpine
    environment:
      POSTGRES_DB: carhms
      POSTGRES_USER: carhms
      POSTGRES_PASSWORD: ${DB_PASSWORD:-carhms_local_only}
    ports:
      - "127.0.0.1:5432:5432"
    volumes:
      - carhms_postgres:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U carhms -d carhms"]
      interval: 4s
      timeout: 3s
      retries: 15
  mailpit:
    image: axllent/mailpit:v1.21
    ports:
      - "127.0.0.1:8025:8025"
    expose:
      - "1025"
  backend:
    build:
      context: .
      dockerfile: Dockerfile.backend
    depends_on:
      db:
        condition: service_healthy
      mailpit:
        condition: service_started
    environment:
      DB_URL: jdbc:postgresql://db:5432/carhms
      DB_USER: carhms
      DB_PASSWORD: ${DB_PASSWORD:-carhms_local_only}
      SMTP_HOST: mailpit
      SMTP_PORT: 1025
      DEMO_SEED: ${DEMO_SEED:-true}
      DEMO_PASSWORD: ${DEMO_PASSWORD:-Demo2026!ChangeMe}
      SEED_CODE: ${SEED_CODE:-CAIRN-INVITATION-2026}
      DEMO_FALLBACK_TRAILS: ${DEMO_FALLBACK_TRAILS:-true}
      NCC_SYNC_START: ${NCC_SYNC_START:-true}
      WEATHER_URL: ${WEATHER_URL:-https://api.open-meteo.com/v1/forecast}
      COOKIE_SECURE: false
    ports:
      - "127.0.0.1:8080:8080"
  frontend:
    build:
      context: .
      dockerfile: Dockerfile.frontend
    depends_on:
      - backend
    ports:
      - "127.0.0.1:4200:80"
volumes:
  carhms_postgres:

```

## `frontend/angular.json`

```json
{
  "$schema": "./node_modules/@angular/cli/lib/config/schema.json",
  "version": 1, "newProjectRoot": "projects",
  "projects": {
    "frontend": {
      "projectType": "application", "root": "", "sourceRoot": "src", "prefix": "app",
      "architect": {
        "build": {
          "builder": "@angular/build:application",
          "options": {
            "outputPath": "dist/frontend", "index": "src/index.html", "browser": "src/main.ts",
            "polyfills": ["zone.js"], "tsConfig": "tsconfig.app.json",
            "styles": ["node_modules/leaflet/dist/leaflet.css", "src/styles.css"],
            "assets": [{"glob":"**/*","input":"public","output":"/"}]
          },
          "configurations": {
            "production": {"optimization":true,"outputHashing":"all"},
            "development": {"optimization":false,"sourceMap":true}
          }, "defaultConfiguration": "production"
        },
        "serve": {"builder":"@angular/build:dev-server","configurations": {
          "development":{"buildTarget":"frontend:build:development"},
          "production":{"buildTarget":"frontend:build:production"}
        },"defaultConfiguration":"development"}
      }
    }
  }
}

```

## `frontend/package.json`

```json
{
  "name": "car-hms-frontend", "version": "0.3.0", "private": true,
  "scripts": {"start": "ng serve --host 0.0.0.0 --port 4200 --proxy-config proxy.conf.json", "build": "ng build --configuration production"},
  "dependencies": {
    "@angular/common": "^20.3.0", "@angular/compiler": "^20.3.0", "@angular/core": "^20.3.0",
    "@angular/forms": "^20.3.0", "@angular/platform-browser": "^20.3.0",
    "leaflet": "^1.9.4", "rxjs": "~7.8.2", "tslib": "^2.8.1", "zone.js": "~0.15.1"
  },
  "devDependencies": {
    "@angular/build": "^20.3.0", "@angular/cli": "^20.3.0",
    "@angular/compiler-cli": "^20.3.0", "@types/leaflet": "^1.9.20", "typescript": "~5.9.2"
  }
}

```

## `frontend/src/app/api.ts`

```typescript
import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';

export type Role = 'HIKER'|'ORGANIZER'|'ADMINISTRATOR';
export interface User {id:string;email:string;name:string;roles:Role[]}
export interface Trail {id:string;name:string;difficulty:string;season:string;lat:number|null;lon:number|null;geometry:string|null;meetingPoint:string}
export interface Hike {id:string;title:string;description:string;organizerId:string;organizerName:string;
 trailId:string;trailName:string;difficulty:string;startsAt:string;deadline:string;durationMinutes:number;
 capacity:number;places:number;status:string;meetingLat:number|null;meetingLon:number|null;
 cancellationReason:string|null;eligible:boolean|null}
export interface Registration {id:string;hikeId:string;hikeTitle:string;startsAt:string;status:string;registeredAt:string;waitPosition:number|null}
export interface Member {id:string;email:string;fullName:string;telephone:string;address:string;birthDate:string;
 emergencyContactName:string;emergencyContactPhone:string;skillLevel:string;membership:string;
 certificateNumber:string|null;certificateExpires:string|null}
@Injectable({providedIn:'root'})
export class Api {
  private readonly http=inject(HttpClient);
  get<T>(path:string):Promise<T>{return firstValueFrom(this.http.get<T>(`/api${path}`));}
  post<T>(path:string,body:unknown={}):Promise<T>{return firstValueFrom(this.http.post<T>(`/api${path}`,body));}
  put<T>(path:string,body:unknown):Promise<T>{return firstValueFrom(this.http.put<T>(`/api${path}`,body));}
  delete<T>(path:string):Promise<T>{return firstValueFrom(this.http.delete<T>(`/api${path}`));}
  async csrf(){await this.get<{token:string}>('/auth/csrf');}
}

```

## `frontend/src/app/app.component.html`

```html
<header class="topbar">
 <div class="shell nav">
  <button class="brand" (click)="tab='catalogue'" aria-label="Accueil Cairn"><span class="logo">▲</span><span>CAIRN <small>RANDONNÉES</small></span></button>
  <nav aria-label="Navigation principale">
    <button [class.active]="tab==='catalogue'" (click)="tab='catalogue'">Découvrir</button>
    <button *ngIf="user" [class.active]="tab==='inscriptions'" (click)="tab='inscriptions'">Mes inscriptions</button>
    <button *ngIf="isOrganizer" [class.active]="tab==='organiser'" (click)="tab='organiser'">Organiser</button>
    <button *ngIf="isAdmin" [class.active]="tab==='administration'" (click)="tab='administration'">Administration</button>
    <button *ngIf="user" [class.active]="tab==='profil'" (click)="tab='profil'">Mon profil</button>
  </nav>
  <div class="account"><span *ngIf="user" class="who">{{user.name}}</span><button class="btn ghost" *ngIf="user" (click)="logout()">Déconnexion</button>
  <button class="btn light" *ngIf="!user" (click)="authMode='login'; tab='profil'">Connexion</button></div>
 </div>
</header>
<main class="shell">
 <section class="hero" *ngIf="tab==='catalogue'">
  <div><p class="eyebrow">CLUB DE RANDONNÉE · OTTAWA–GATINEAU</p><h1>La nature est<br/><em>notre point de rencontre.</em></h1>
  <p>Explorez les sentiers, trouvez une randonnée adaptée à votre niveau et partagez l'aventure.</p>
  <div class="hero-actions"><button class="btn primary" (click)="tab='catalogue'">Voir les randonnées ↓</button>
  <span class="pill">Données CCN · cartographie interactive</span></div></div>
  <div class="hero-art"><div class="sun"></div><div class="mountain back"></div><div class="mountain front"></div><span class="art-caption">DES SENTIERS, DES RENCONTRES.</span></div>
 </section>
 <div *ngIf="notice" class="alert success" role="status">{{notice}} <button (click)="notice=''" aria-label="Fermer">×</button></div>
 <div *ngIf="error" class="alert danger" role="alert">{{error}} <button (click)="error=''" aria-label="Fermer">×</button></div>

 <section *ngIf="tab==='catalogue'" id="catalogue" class="section">
  <div class="section-heading"><div><p class="eyebrow dark">LES PROCHAINES SORTIES</p><h2>Randonnées à découvrir</h2></div><span class="count">{{filteredHikes.length}} randonnée(s)</span></div>
  <div class="filters card"><label>Rechercher <input [(ngModel)]="filter" placeholder="Nom du sentier ou de la randonnée" /></label>
   <label>Difficulté <select [(ngModel)]="difficulty"><option value="">Toutes</option><option value="EASY">Facile</option><option value="MODERATE">Modérée</option><option value="DIFFICULT">Difficile</option><option value="VERY_DIFFICULT">Très difficile</option></select></label>
   <label>Date <input type="date" [(ngModel)]="date" /></label><button class="btn ghost" (click)="filter='';date='';difficulty=''">Effacer</button></div>
  <p *ngIf="!trails.length" class="note">Aucun sentier dans le catalogue local. Un administrateur peut importer les segments officiels de la CCN.</p>
  <div class="hike-grid"><article class="card hike-card" *ngFor="let h of filteredHikes">
   <div class="hike-thumb"><span class="thumb-icon">↟</span><span class="tag">{{difficultyLabel(h.difficulty)}}</span></div>
   <div class="hike-inner"><div class="meta"><span>{{h.startsAt | date:'dd MMM yyyy, HH:mm'}}</span><span class="status" [class.full]="h.status==='FULL'">{{labelStatus(h.status)}}</span></div>
   <h3>{{h.title}}</h3><p class="muted">{{h.trailName}} · Guide : {{h.organizerName}}</p><p class="desc">{{h.description}}</p>
   <div class="card-bottom"><span><strong>{{h.places}}</strong> place(s) restante(s)</span><button class="btn outline" (click)="selected=h">Détails & carte →</button></div></div></article></div>
  <p *ngIf="!filteredHikes.length" class="empty">Aucune randonnée correspondante. Modifiez les filtres ou revenez plus tard.</p>
  <div *ngIf="selected" class="card detail"><div class="section-heading"><div><p class="eyebrow dark">FICHE RANDONNÉE</p><h2>{{selected.title}}</h2></div><button class="btn ghost" (click)="selected=null">Fermer ×</button></div>
    <div class="two-cols"><div><p><b>Sentier :</b> {{selected.trailName}} · {{difficultyLabel(selected.difficulty)}}</p>
     <p><b>Départ :</b> {{selected.startsAt | date:'dd/MM/yyyy HH:mm'}} · <b>Durée :</b> {{selected.durationMinutes}} min</p>
     <p><b>Places :</b> {{selected.places}} / {{selected.capacity}} · <b>Guide :</b> {{selected.organizerName}}</p>
     <p><b>Point de rencontre :</b> {{selected.meetingLat}}, {{selected.meetingLon}}</p>
     <p *ngIf="selectedTrail?.id?.startsWith('DEMO')" class="note">Attention : parcours synthétique pour la démonstration, non issu de la CCN.</p>
     <button *ngIf="user && selected.status!=='CANCELLED'" class="btn primary" [disabled]="busy" (click)="signUp(selected)">{{selected.status==='FULL'?'Rejoindre la liste d’attente':'S’inscrire à la randonnée'}}</button>
     <p *ngIf="!user">Connectez-vous pour vous inscrire.</p>
     </div><app-trail-map [geometry]="selectedTrail?.geometry||null" [lat]="selected.meetingLat" [lon]="selected.meetingLon" /></div>
  </div>
 </section>

 <section *ngIf="tab==='profil' && !user" class="auth-layout section"><div class="card auth-card"><p class="eyebrow dark">BIENVENUE AU CAIRN</p><h2>{{authMode==='login'?'Se connecter':'Créer mon compte'}}</h2>
  <div class="segmented"><button [class.selected]="authMode==='login'" (click)="authMode='login'">Connexion</button><button [class.selected]="authMode==='register'" (click)="authMode='register'">Inscription</button></div>
  <form *ngIf="authMode==='login'" (ngSubmit)="login()"><label>Courriel <input name="email" type="email" required [(ngModel)]="loginEmail" /></label>
   <label>Mot de passe <input name="password" type="password" required [(ngModel)]="loginPassword" /></label><button class="btn primary wide" [disabled]="busy">Connexion</button></form>
  <form *ngIf="authMode==='register'" (ngSubmit)="register()" class="form-grid">
   <label>Code d'invitation<input name="invite" required [(ngModel)]="registration.invitationCode" /></label>
   <label>Courriel<input name="email" type="email" required [(ngModel)]="registration.email" /></label>
   <label>Mot de passe (8 caractères minimum)<input name="pw" type="password" required minlength="8" [(ngModel)]="registration.password" /></label>
   <label>Nom complet<input name="full" required [(ngModel)]="registration.fullName" /></label>
   <label>Téléphone<input name="tel" required [(ngModel)]="registration.telephone" /></label>
   <label>Adresse<input name="addr" required [(ngModel)]="registration.address" /></label>
   <label>Date de naissance<input name="birth" type="date" required [(ngModel)]="registration.birthDate" /></label>
   <label>Nom du contact d'urgence<input name="contact" required [(ngModel)]="registration.emergencyContactName" /></label>
   <label>Téléphone d'urgence<input name="ctel" required [(ngModel)]="registration.emergencyContactPhone" /></label>
   <label>Niveau<select name="level" [(ngModel)]="registration.skillLevel"><option value="BEGINNER">Débutant</option><option value="INTERMEDIATE">Intermédiaire</option><option value="ADVANCED">Avancé</option><option value="EXPERT">Expert</option></select></label>
   <label>Nom du tuteur (si mineur)<input name="guardian" [(ngModel)]="registration.guardianName" /></label>
   <label class="check"><input type="checkbox" name="guardianWaiver" [(ngModel)]="registration.guardianAcceptedWaiver" /> Consentement du tuteur si mineur</label>
   <label class="check span2"><input type="checkbox" name="waiver" required [(ngModel)]="registration.waiverAccepted" /> J'accepte la décharge de responsabilité.</label>
   <button class="btn primary wide span2" [disabled]="busy">Créer mon compte</button>
  </form>
 </div><div class="auth-aside"><span class="big-icon">✦</span><h2>Chaque sentier commence par une rencontre.</h2><p>Rejoignez les sorties du club grâce à votre invitation.</p></div></section>

 <section *ngIf="tab==='inscriptions' && user" class="section"><p class="eyebrow dark">ESPACE RANDONNEUR</p><h2>Mes inscriptions</h2>
  <div class="card table-wrap"><table><thead><tr><th>Randonnée</th><th>Date</th><th>Statut</th><th>Position</th><th>Action</th></tr></thead>
   <tbody><tr *ngFor="let r of own"><td>{{r.hikeTitle}}</td><td>{{r.startsAt | date:'dd/MM/yyyy HH:mm'}}</td><td><span class="status">{{labelStatus(r.status)}}</span></td><td>{{r.waitPosition||'—'}}</td>
    <td><button class="btn textbutton" *ngIf="r.status!=='CANCELLED'" [disabled]="busy" (click)="cancelRegistration(r)">Annuler mon inscription</button></td></tr></tbody></table>
    <p *ngIf="!own.length" class="empty">Vous n'avez aucune inscription. Explorez le catalogue !</p></div></section>

 <section *ngIf="tab==='profil' && user && profile" class="section"><p class="eyebrow dark">MON COMPTE</p><h2>Mes informations</h2>
  <form class="card form-grid profile-form" (ngSubmit)="saveProfile()"><label>Courriel (identifiant)<input disabled [value]="profile.email" /></label><label>Nom complet<input name="full" required [(ngModel)]="profile.fullName" /></label>
   <label>Téléphone<input name="tel" required [(ngModel)]="profile.telephone" /></label><label>Adresse<input name="addr" required [(ngModel)]="profile.address" /></label>
   <label>Contact d'urgence<input name="em" required [(ngModel)]="profile.emergencyContactName" /></label><label>Téléphone d'urgence<input name="emphone" required [(ngModel)]="profile.emergencyContactPhone" /></label>
   <label>Niveau<select name="level" [(ngModel)]="profile.skillLevel"><option value="BEGINNER">Débutant</option><option value="INTERMEDIATE">Intermédiaire</option><option value="ADVANCED">Avancé</option><option value="EXPERT">Expert</option></select></label>
   <label>Adhésion<input [value]="labelStatus(profile.membership)" disabled /></label><button class="btn primary span2" [disabled]="busy">Enregistrer mon profil</button></form></section>

 <section *ngIf="tab==='organiser' && isOrganizer" class="section"><p class="eyebrow dark">ESPACE ORGANISATEUR</p><h2>Préparer une randonnée</h2>
  <div class="card two-cols form-pad"><form class="form-grid" (ngSubmit)="createHike()">
    <label class="span2">Titre de la randonnée<input name="title" required [(ngModel)]="newHike.title" /></label>
    <label class="span2">Description<textarea name="desc" rows="3" required [(ngModel)]="newHike.description"></textarea></label>
    <label class="span2">Sentier officiel CCN<select name="trail" required [(ngModel)]="newHike.trailId" (change)="onChooseTrail()"><option *ngFor="let t of trails" [value]="t.id">{{t.name}} — {{difficultyLabel(t.difficulty)}} {{t.id.startsWith('DEMO')?'[DÉMO]':''}}</option></select></label>
    <label>Date et heure<input type="datetime-local" name="start" required [(ngModel)]="newHike.startAt" /></label>
    <label>Limite des inscriptions<input type="datetime-local" name="deadline" required [(ngModel)]="newHike.deadline" /></label>
    <label>Durée (minutes)<input type="number" name="duration" required min="1" [(ngModel)]="newHike.durationMinutes" /></label>
    <label>Capacité<input type="number" name="capacity" required min="1" [(ngModel)]="newHike.capacity" /></label>
    <p class="note span2">Point de rencontre : cliquez sur la carte pour définir l'endroit exact.<br/>{{newHike.meetingLat||'—'}}, {{newHike.meetingLon||'—'}}</p>
    <button class="btn primary span2" [disabled]="busy">Créer la randonnée →</button>
   </form><div><h3>Choisir le point de rencontre</h3><app-trail-map [geometry]="trail?.geometry||null" [lat]="newHike.meetingLat" [lon]="newHike.meetingLon" [picking]="true" (pointSelected)="onMapPoint($event)" />
   <p class="muted">Le tracé du segment est issu du catalogue local de la CCN lorsqu'il est disponible.</p></div></div>
  <div class="section-heading separate"><h2>Mes randonnées organisées</h2></div><div class="card table-wrap"><table><thead><tr><th>Titre</th><th>Date</th><th>Statut</th><th>Action</th></tr></thead><tbody>
   <tr *ngFor="let h of ownHikes"><td>{{h.title}}</td><td>{{h.startsAt | date:'dd/MM/yyyy HH:mm'}}</td><td>{{labelStatus(h.status)}}</td>
   <td><button class="btn textbutton" *ngIf="h.status!=='CANCELLED'&&h.status!=='COMPLETED'" (click)="cancelHike(h)">Annuler la randonnée</button></td></tr></tbody></table></div>
 </section>

 <section *ngIf="tab==='administration' && isAdmin" class="section"><p class="eyebrow dark">PILOTAGE DU CLUB</p><h2>Administration</h2>
  <div class="admin-grid"><div class="card admin-tile"><h3>Sentiers CCN</h3><p>Actualiser la copie locale des segments officiels.</p><button class="btn primary" [disabled]="busy" (click)="synchronize()">Synchroniser la CCN</button></div>
   <div class="card admin-tile"><h3>Fermeture automatique</h3><p>Fermer les randonnées dont la date limite est dépassée.</p><button class="btn outline" [disabled]="busy" (click)="closeJob()">Déclencher maintenant</button></div>
   <div class="card admin-tile"><h3>Rappels de randonnée</h3><p>Émettre les rappels pour les randonnées de demain.</p><button class="btn outline" [disabled]="busy" (click)="reminderJob()">Envoyer les rappels</button></div>
   <div class="card admin-tile"><h3>Panne météo</h3><p>Tester l'envoi des rappels sans prévisions.</p><button class="btn" [class.warn]="weatherDown" [class.outline]="!weatherDown" [disabled]="busy" (click)="toggleWeather()">{{weatherDown?'Réactiver la météo':'Simuler une panne'}}</button></div>
  </div>
  <h3 class="separate">Gestion des membres</h3><div class="card table-wrap"><table><thead><tr><th>Nom</th><th>Courriel</th><th>Adhésion</th><th>Certification</th><th>Actions</th></tr></thead><tbody>
  <tr *ngFor="let m of adminMembers"><td>{{m.fullName}}</td><td>{{m.email}}</td><td><select [(ngModel)]="m.membership"><option value="ACTIVE">Active</option><option value="EXPIRED">Expirée</option><option value="SUSPENDED">Suspendue</option></select></td>
  <td>{{m.certificateNumber||'Non certifié'}}</td><td><button class="btn textbutton" (click)="membership(m)">Enregistrer</button><button *ngIf="!m.certificateNumber" class="btn textbutton" (click)="approve(m)">Approuver guide</button></td></tr></tbody></table></div>
  <div class="admin-grid separate"><div class="card admin-tile"><h3>Créer un code d'invitation</h3><input [(ngModel)]="newInvitation" /><button class="btn primary" [disabled]="busy" (click)="addInvitation()">Ajouter le code</button></div>
   <div class="card admin-tile"><h3>Rapport d'utilisation</h3><label>Sentier<select [(ngModel)]="reportTrail"><option *ngFor="let t of trails" [value]="t.id">{{t.name}}</option></select></label>
    <label>Du<input type="date" [(ngModel)]="reportStart" /></label><label>Au<input type="date" [(ngModel)]="reportEnd" /></label>
    <button class="btn primary" (click)="getReport()">Générer le rapport</button>
    <div class="report" *ngIf="report"><b>{{report.hikes}}</b> randonnées · <b>{{report.confirmedRegistrations}}</b> inscriptions confirmées · <b>{{report.cancelledHikes}}</b> annulations</div></div>
  </div>
  <div class="card admin-tile separate"><div class="section-heading"><h3>Courriels en attente ou envoyés</h3><button class="btn outline" (click)="loadOutbox()">Rafraîchir</button></div>
   <p class="muted">Pour lire les courriels reçus dans Mailpit : <a href="http://localhost:8025" target="_blank" rel="noopener">localhost:8025</a>.</p>
   <div class="table-wrap"><table><thead><tr><th>Destinataire</th><th>Objet</th><th>Envois</th><th>État</th></tr></thead>
    <tbody><tr *ngFor="let row of outbox"><td>{{row.recipient}}</td><td>{{row.subject}}</td><td>{{row.attempts}}</td><td>{{row.sentAt?'Envoyé':'En attente'}}</td></tr></tbody></table></div>
  </div>
 </section>
</main>
<footer class="footer"><div class="shell"><b>▲ CAIRN</b><span>Club de randonnée · Projet universitaire SEG 3502</span><span>Sources cartographiques : CCN / OpenStreetMap</span></div></footer>

```

## `frontend/src/app/app.component.ts`

```typescript
import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Api, Hike, Member, Registration, Trail, User } from './api';
import { TrailMapComponent } from './trail-map.component';

type Tab = 'catalogue'|'inscriptions'|'organiser'|'administration'|'profil';
@Component({selector:'app-root',standalone:true,imports:[CommonModule,FormsModule,TrailMapComponent],
 templateUrl:'./app.component.html'})
export class AppComponent implements OnInit {
 private readonly api=inject(Api);
 user:User|null=null; profile:Member|null=null;
 tab:Tab='catalogue'; authMode:'login'|'register'='login';
 hikes:Hike[]=[]; trails:Trail[]=[]; own:Registration[]=[]; ownHikes:Hike[]=[]; adminMembers:Member[]=[];
 outbox:any[]=[]; report:any=null;
 busy=false; notice=''; error='';
 selected:Hike|null=null;
 filter='';difficulty='';date='';
 loginEmail='randonneur@cairn.local';loginPassword='Demo2026!ChangeMe';
 registration:any={invitationCode:'CAIRN-INVITATION-2026',email:'',password:'',fullName:'',telephone:'',address:'',birthDate:'2000-01-01',emergencyContactName:'',emergencyContactPhone:'',skillLevel:'BEGINNER',waiverAccepted:false,guardianName:null,guardianAcceptedWaiver:false};
 newHike:any={title:'Randonnée découverte',description:'Parcours encadré par le Club Cairn.',trailId:'',startAt:'',durationMinutes:120,deadline:'',capacity:6,meetingLat:null,meetingLon:null};
 newInvitation='CAIRN-INVITATION-2027'; reportTrail=''; reportStart='2026-01-01';reportEnd='2027-12-31';
 weatherDown=false;

 async ngOnInit(){
   const now=new Date(),tomorrow=new Date(now.getTime()+86400000),deadline=new Date(now.getTime()+3600000);
   tomorrow.setHours(15,0,0,0);
   this.newHike.startAt=this.localDateTime(tomorrow);this.newHike.deadline=this.localDateTime(deadline);
   try{await this.api.csrf();}catch{}
   try{this.user=await this.api.get<User>('/auth/me');}catch{}
   await this.refresh();
 }
 localDateTime(d:Date){const z=(v:number)=>String(v).padStart(2,'0');return `${d.getFullYear()}-${z(d.getMonth()+1)}-${z(d.getDate())}T${z(d.getHours())}:${z(d.getMinutes())}`;}
 get isOrganizer(){return !!this.user?.roles.some(r=>r==='ORGANIZER'||r==='ADMINISTRATOR');}
 get isAdmin(){return this.user?.roles.includes('ADMINISTRATOR')??false;}
 get trail(){return this.trails.find(t=>t.id===this.newHike.trailId)||null;}
 get selectedTrail(){return this.trails.find(t=>t.id===this.selected?.trailId)||null;}
 get filteredHikes(){return this.hikes.filter(h=>
    (!this.filter||(`${h.title} ${h.trailName}`).toLowerCase().includes(this.filter.toLowerCase()))&&
    (!this.difficulty||h.difficulty===this.difficulty)&&(!this.date||h.startsAt.slice(0,10)===this.date));}
 async task(action:()=>Promise<unknown>,ok='Opération effectuée'){
   this.error='';this.notice='';this.busy=true;
   try{await action();this.notice=ok;await this.refresh();}catch(e:any){
     this.error=e?.error?.erreur||e?.error?.message||e?.message||'Une erreur est survenue.';
   }finally{this.busy=false;}
 }
 async refresh(){
   try{this.trails=await this.api.get<Trail[]>('/trails');this.hikes=await this.api.get<Hike[]>('/hikes');
     if(!this.newHike.trailId&&this.trails.length)this.newHike.trailId=this.trails[0].id;
     if(!this.reportTrail&&this.trails.length)this.reportTrail=this.trails[0].id;
     if(this.selected)this.selected=this.hikes.find(h=>h.id===this.selected?.id)||null;
     if(this.user){this.profile=await this.api.get<Member>('/hikers/me');this.own=await this.api.get<Registration[]>('/my/registrations');
       if(this.isOrganizer)this.ownHikes=await this.api.get<Hike[]>('/my/hikes');
       if(this.isAdmin)this.adminMembers=await this.api.get<Member[]>('/admin/members');}
   }catch(e:any){this.error=e?.error?.erreur||e?.message||'Impossible de charger les données.';}
 }
 async login(){await this.task(async()=>{
     await this.api.csrf();this.user=await this.api.post<User>('/auth/login',{email:this.loginEmail,password:this.loginPassword});
     this.tab='catalogue';
   },'Connexion réussie.');}
 async logout(){await this.task(async()=>{
     await this.api.post('/auth/logout');this.user=null;this.profile=null;this.own=[];this.adminMembers=[];this.tab='catalogue';
     await this.api.csrf();
   },'Déconnexion réussie.');}
 async register(){await this.task(async()=>{await this.api.csrf();await this.api.post('/hikers/register',this.registration);this.authMode='login';this.loginEmail=this.registration.email;},'Compte créé. Connectez-vous.');}
 async signUp(h:Hike){await this.task(()=>this.api.post(`/hikes/${h.id}/signups`), 'Votre demande d’inscription a été enregistrée.');}
 async cancelRegistration(r:Registration){if(!confirm('Annuler cette inscription ?'))return;
   await this.task(()=>this.api.delete(`/my/registrations/${r.id}`),'Inscription annulée.');}
 async saveProfile(){if(!this.profile)return;
   const p=this.profile;
   await this.task(()=>this.api.put('/hikers/me',{fullName:p.fullName,telephone:p.telephone,address:p.address,
     emergencyContactName:p.emergencyContactName,emergencyContactPhone:p.emergencyContactPhone,skillLevel:p.skillLevel}),'Profil mis à jour.');}
 async createHike(){const b=this.newHike;
   await this.task(async()=>{await this.api.post('/hikes',{...b,startAt:new Date(b.startAt).toISOString(),deadline:new Date(b.deadline).toISOString()});this.tab='catalogue';},'Randonnée créée.');}
 async cancelHike(h:Hike){const reason=prompt('Motif de l’annulation :');if(!reason?.trim())return;
   await this.task(()=>this.api.post(`/hikes/${h.id}/cancel`,{reason}),'Randonnée annulée.');}
 async membership(m:Member){await this.task(()=>this.api.put(`/admin/members/${m.id}/membership`,{status:m.membership}),'Adhésion modifiée.');}
 async approve(m:Member){const n=prompt('Numéro de certificat :',`CERT-${m.fullName.slice(0,4).toUpperCase()}`);if(!n)return;
   await this.task(()=>this.api.post(`/admin/members/${m.id}/organizer`,{certificateNumber:n,issueDate:'2026-01-01',expirationDate:'2035-12-31',maximumDifficulty:'VERY_DIFFICULT'}),'Organisateur approuvé.');}
 async addInvitation(){await this.task(()=>this.api.post('/admin/invitations',{code:this.newInvitation}),'Code d’invitation créé.');}
 async synchronize(){await this.task(()=>this.api.post('/admin/trails/sync'), 'Synchronisation CCN terminée (vérifiez le catalogue).');}
 async closeJob(){await this.task(()=>this.api.post('/admin/jobs/close'),'Vérification des fermetures effectuée.');}
 async reminderJob(){await this.task(()=>this.api.post('/admin/jobs/remind'),'Rappels générés (voir Mailpit).');}
 async toggleWeather(){const next=!this.weatherDown;
   await this.task(async()=>{await this.api.post(`/admin/weather/outage?enabled=${next}`);this.weatherDown=next;},
     next?'Panne météo simulée.':'Service météorologique réactivé.');}
 async getReport(){await this.task(async()=>{this.report=await this.api.get(`/admin/report?trailId=${encodeURIComponent(this.reportTrail)}&from=${this.reportStart}&to=${this.reportEnd}`);},'Rapport généré.');}
 async loadOutbox(){await this.task(async()=>{this.outbox=await this.api.get<any[]>('/admin/outbox');},'File de courriels actualisée.');}
 onChooseTrail(){this.newHike.meetingLat=this.trail?.lat;this.newHike.meetingLon=this.trail?.lon;}
 onMapPoint(event:{lat:number;lon:number}){this.newHike.meetingLat=event.lat;this.newHike.meetingLon=event.lon;}
 labelStatus(s:string){return ({OPEN:'Ouverte',FULL:'Complète',CLOSED:'Fermée',CANCELLED:'Annulée',COMPLETED:'Terminée',CONFIRMED:'Confirmée',WAITLISTED:'Liste d’attente',ACTIVE:'Active',EXPIRED:'Expirée',SUSPENDED:'Suspendue'} as Record<string,string>)[s]||s;}
 difficultyLabel(s:string){return ({EASY:'Facile',MODERATE:'Modérée',DIFFICULT:'Difficile',VERY_DIFFICULT:'Très difficile'} as Record<string,string>)[s]||s;}
}

```

## `frontend/src/app/trail-map.component.ts`

```typescript
import { AfterViewInit, Component, ElementRef, EventEmitter, Input, OnChanges, OnDestroy, Output, SimpleChanges, ViewChild } from '@angular/core';
import * as L from 'leaflet';

@Component({selector:'app-trail-map',standalone:true,template:`<div #map class="trail-map" aria-label="Carte du sentier"></div>`,
 styles:[`.trail-map{width:100%;height:330px;border-radius:15px;z-index:0}`]})
export class TrailMapComponent implements AfterViewInit,OnChanges,OnDestroy {
 @Input() geometry:string|null=null;
 @Input() lat:number|null=null;
 @Input() lon:number|null=null;
 @Input() picking=false;
 @Output() pointSelected=new EventEmitter<{lat:number,lon:number}>();
 @ViewChild('map') mapElement!:ElementRef<HTMLDivElement>;
 private map?:L.Map;
 private geometryLayer?:L.GeoJSON;
 private marker?:L.CircleMarker;
 ngAfterViewInit(){
   this.map=L.map(this.mapElement.nativeElement,{scrollWheelZoom:false}).setView([45.46,-75.75],11);
   L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png',{
     attribution:'&copy; OpenStreetMap contributors',maxZoom:19}).addTo(this.map);
   this.map.on('click',(event:L.LeafletMouseEvent)=>{
     if(this.picking){this.pointSelected.emit({lat:event.latlng.lat,lon:event.latlng.lng});}
   });
   this.redraw();
   setTimeout(()=>this.map?.invalidateSize(),100);
 }
 ngOnChanges(_:SimpleChanges){this.redraw();}
 ngOnDestroy(){this.map?.remove();}
 private redraw(){
   if(!this.map)return;
   if(this.geometryLayer){this.map.removeLayer(this.geometryLayer);this.geometryLayer=undefined;}
   if(this.marker){this.map.removeLayer(this.marker);this.marker=undefined;}
   if(this.geometry){
     try{
       const shape=JSON.parse(this.geometry);
       this.geometryLayer=L.geoJSON(shape,{style:{color:'#2a8270',weight:5,opacity:.88}}).addTo(this.map);
       const b=this.geometryLayer.getBounds();if(b.isValid())this.map.fitBounds(b.pad(.23));
     }catch{/* GeoJSON absent ou invalide : afficher le repère */}
   }
   if(this.lat!=null && this.lon!=null){
     this.marker=L.circleMarker([this.lat,this.lon],{radius:10,color:'#d49b44',fillColor:'#f2c66f',fillOpacity:1,weight:3}).addTo(this.map).bindPopup('Point de rencontre');
     if(!this.geometryLayer)this.map.setView([this.lat,this.lon],13);
   }
 }
}

```

## `frontend/src/index.html`

```html
<!doctype html><html lang="fr"><head><meta charset="utf-8"><title>Cairn — Randonnées</title>
<meta name="viewport" content="width=device-width, initial-scale=1"><meta name="theme-color" content="#123a32"></head>
<body><app-root></app-root></body></html>

```

## `frontend/src/main.ts`

```typescript
import { bootstrapApplication } from '@angular/platform-browser';
import { provideZoneChangeDetection } from '@angular/core';
import { provideHttpClient, withXsrfConfiguration } from '@angular/common/http';
import { AppComponent } from './app/app.component';
bootstrapApplication(AppComponent, {
  providers: [
    provideZoneChangeDetection({eventCoalescing:true}),
    provideHttpClient(withXsrfConfiguration({cookieName:'XSRF-TOKEN',headerName:'X-XSRF-TOKEN'}))
  ]
}).catch(console.error);

```

## `frontend/src/styles.css`

```css
@import url('https://fonts.googleapis.com/css2?family=DM+Sans:wght@400;500;600;700&family=Playfair+Display:ital,wght@0,500;0,600;0,700;1,500&display=swap');
:root{font-family:'DM Sans',Arial,sans-serif;color:#183d36;background:#f5f6f1;font-size:15px}
*{box-sizing:border-box}body{margin:0}button,input,textarea,select{font:inherit}button{cursor:pointer}a{color:#286b5b}h1,h2,h3,p{margin-top:0}h1,h2,h3{line-height:1.18}h1,h2{font-family:'Playfair Display',Georgia,serif}h1{font-size:clamp(2.7rem,5.2vw,5.2rem);font-weight:600;letter-spacing:-1.2px}h1 em{font-weight:500;color:#ecd8a5}h2{font-size:2.2rem}h3{font-size:1.2rem}button:disabled{opacity:.55;cursor:not-allowed}
.shell{max-width:1250px;padding:0 30px;margin:auto}.topbar{position:sticky;top:0;background:#f9faf6ee;backdrop-filter:blur(12px);z-index:500;border-bottom:1px solid #dce4d9}.nav{min-height:86px;display:flex;align-items:center;gap:25px;justify-content:space-between}.brand{display:flex;align-items:center;gap:10px;border:0;background:none;color:#194d3e;font-weight:800;font-size:1.18rem;letter-spacing:2px;text-align:left}.brand small{display:block;letter-spacing:3px;font-size:.52rem;font-weight:600}.logo{background:#204e43;color:#efdec1;border-radius:9px;padding:12px;font-size:1.6rem}.nav nav{display:flex;gap:5px;align-items:center;flex-wrap:wrap}.nav nav button{border:0;background:transparent;padding:10px 12px;color:#3c6558;border-radius:8px;font-size:.87rem}.nav nav button:hover,.nav nav button.active{background:#e3ece5;color:#184a38}.account{display:flex;align-items:center;gap:10px}.who{font-size:.85rem;color:#486b5f}.btn{border:1px solid transparent;padding:11px 18px;border-radius:9px;font-weight:700;display:inline-block;text-decoration:none;white-space:nowrap}.btn.primary{background:#214d41;color:#fff}.btn.primary:hover{background:#35685b}.btn.light{background:#dce8d9;color:#214d41}.btn.ghost{border-color:#d1dfd4;background:transparent;color:#245647}.btn.outline{border-color:#286955;background:#fff;color:#286955}.btn.warn{background:#fee0cb;color:#833e27}.btn.textbutton{background:transparent;color:#205e50;border:0;text-decoration:underline;padding:7px 10px}.btn.wide{width:100%}
.hero{background:linear-gradient(120deg,#163c33,#2a594d);color:#fff;min-height:405px;border-radius:0 0 24px 24px;padding:50px 45px;display:grid;grid-template-columns:1.2fr 1fr;gap:20px;overflow:hidden}.hero p{color:#d3e1d6;font-size:1.04rem;max-width:470px}.hero h1{margin-bottom:25px}.eyebrow{letter-spacing:2.8px;font-weight:800;font-size:.73rem!important;color:#b2d4c1!important;margin-bottom:15px}.eyebrow.dark{color:#528271!important}.hero-actions{display:flex;align-items:center;gap:18px;flex-wrap:wrap}.hero .primary{background:#f1ca79;color:#264539}.pill{border:1px solid #7aa093;border-radius:22px;padding:9px 13px;font-size:.73rem}.hero-art{position:relative;align-self:stretch;min-height:260px}.sun{position:absolute;width:160px;height:160px;right:17%;top:7%;background:#ecbf72;border-radius:50%}.mountain{position:absolute;bottom:-80px;left:-10%;width:130%;height:90%;clip-path:polygon(0 83%,18% 46%,33% 71%,55% 12%,78% 56%,91% 29%,100% 55%,100% 100%,0 100%)}.mountain.back{background:#527e70;opacity:.9;transform:translate(50px,-6px)}.mountain.front{background:#10382f;transform:translateY(40px)}.art-caption{position:absolute;bottom:0;right:0;letter-spacing:2px;font-size:.62rem;color:#b7d1be}.section{padding:58px 0}.section-heading{display:flex;justify-content:space-between;align-items:center;gap:20px;margin-bottom:22px}.section-heading h2{margin:0}.count{color:#58776d;font-weight:600}.card{background:#fff;border:1px solid #e4e9e2;border-radius:15px;box-shadow:0 4px 26px #29423608}.filters{padding:20px;display:grid;grid-template-columns:2fr 1fr 1fr auto;gap:16px;align-items:end;margin-bottom:25px}label{display:flex;flex-direction:column;gap:8px;font-weight:700;font-size:.85rem;color:#386052}input,select,textarea{background:#fbfcfa;border:1px solid #cddbd0;padding:12px;border-radius:8px;color:#244a3d;width:100%;min-width:0;outline:none}input:focus,select:focus,textarea:focus{border-color:#4e977e;box-shadow:0 0 0 3px #4e977e22}.hike-grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:22px}.hike-card{overflow:hidden}.hike-thumb{height:122px;background:linear-gradient(145deg,#c7decf,#e3e9cf);position:relative;display:flex;align-items:center;justify-content:center}.thumb-icon{font-size:5rem;color:#608c78;transform:rotate(-12deg)}.tag{position:absolute;top:16px;left:17px;background:#fffffff0;padding:7px 10px;border-radius:8px;font-size:.75rem;font-weight:700}.hike-inner{padding:22px}.meta{display:flex;justify-content:space-between;gap:8px;font-size:.78rem;color:#628273;font-weight:600}.status{display:inline-block;background:#e0f3e8;border-radius:20px;color:#2d714e;padding:4px 9px;white-space:nowrap}.status.full{background:#fef1d5;color:#8c5c16}.hike-inner h3{margin:18px 0 8px}.muted{color:#658074;font-size:.89rem}.desc{color:#4c665c;min-height:45px;font-size:.91rem}.card-bottom{display:flex;align-items:center;justify-content:space-between;gap:9px;border-top:1px solid #e9eee8;padding-top:16px;font-size:.85rem}.card-bottom .btn{font-size:.78rem;padding:10px}.detail{margin-top:32px;padding:28px}.detail p{line-height:1.65}.two-cols{display:grid;grid-template-columns:1fr 1fr;gap:35px;align-items:start}.two-cols form{min-width:0}.note{padding:15px;background:#fff4db;border:1px solid #ead4a5;border-radius:9px;color:#6b521f;font-size:.9rem}.empty{padding:30px;text-align:center;color:#618071}.alert{margin-top:18px;padding:14px 18px;border-radius:11px;display:flex;justify-content:space-between}.alert button{border:none;background:none;font-size:20px}.alert.success{background:#ddf2e6;color:#246646}.alert.danger{background:#fae0db;color:#912e28}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:17px}.span2{grid-column:span 2}.form-pad{padding:25px}.profile-form{padding:25px;max-width:820px}.separate{margin-top:40px}.table-wrap{overflow:auto}table{width:100%;border-collapse:collapse;text-align:left;font-size:.9rem}th,td{padding:15px 17px;border-bottom:1px solid #e9eee8}th{background:#edf4ed;color:#356250;font-size:.82rem}td{color:#3f6255}.auth-layout{display:grid;grid-template-columns:1fr .8fr;gap:25px}.auth-card{padding:30px}.auth-card h2{margin-bottom:20px}.auth-card form{display:grid;gap:15px}.auth-aside{background:#dce9db;padding:50px 34px;border-radius:15px;color:#265945;display:flex;flex-direction:column;justify-content:center}.auth-aside h2{font-size:2.4rem}.big-icon{font-size:6rem;color:#79a189}.segmented{display:flex;background:#f0f5ef;padding:4px;border-radius:10px;margin-bottom:20px}.segmented button{flex:1;border:0;background:transparent;padding:12px;border-radius:8px;color:#3d6557}.segmented button.selected{background:#fff;box-shadow:0 2px 6px #0001}.check{flex-direction:row;align-items:center}.check input{width:auto}.admin-grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:16px}.admin-tile{padding:21px}.admin-tile p{color:#60796e;font-size:.86rem}.admin-tile label{margin:12px 0}.admin-tile button{margin-top:7px}.report{background:#e7f5e8;padding:14px;border-radius:9px;margin-top:14px;font-size:.87rem}.footer{background:#183f34;color:#daece2;padding:28px 0;margin-top:40px}.footer .shell{display:flex;gap:25px;justify-content:space-between;flex-wrap:wrap}.footer span{font-size:.78rem;color:#a6c4b6}
@media(max-width:1050px){.hike-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.admin-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.nav{flex-wrap:wrap;padding:10px 30px}.nav nav{order:3;width:100%;justify-content:center}.filters{grid-template-columns:1fr 1fr}.hero{grid-template-columns:1fr .65fr}.who{display:none}}
@media(max-width:720px){.shell{padding:0 16px}.hero{grid-template-columns:1fr;padding:38px 25px}.hero-art{min-height:170px}.hike-grid,.two-cols,.auth-layout{grid-template-columns:1fr}.admin-grid{grid-template-columns:1fr}.filters{grid-template-columns:1fr}.form-grid{grid-template-columns:1fr}.span2{grid-column:span 1}.section{padding:35px 0}.section-heading{flex-wrap:wrap}.nav{gap:10px;padding:10px 16px}.nav nav{justify-content:flex-start;overflow:auto;flex-wrap:nowrap}.nav nav button{white-space:nowrap}}

```

## `nginx.conf`

```nginx
server {
  listen 80;
  server_name _;
  root /usr/share/nginx/html;
  index index.html;
  location /api/ {
    proxy_pass http://backend:8080;
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_read_timeout 30s;
  }
  location / { try_files $uri $uri/ /index.html; }
  add_header X-Content-Type-Options nosniff always;
  add_header Referrer-Policy strict-origin-when-cross-origin always;
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/CarHmsApplication.kt`

```kotlin
package ca.uottawa.seg3102.carhms

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication
@EnableScheduling
class CarHmsApplication

fun main(args: Array<String>) {
    runApplication<CarHmsApplication>(*args)
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/application/dtos/queries/Queries.kt`

```kotlin
package ca.uottawa.seg3102.carhms.application.dtos.queries

import ca.uottawa.seg3102.carhms.domain.members.MembershipStatus
import ca.uottawa.seg3102.carhms.domain.members.SkillLevel
import ca.uottawa.seg3102.carhms.domain.trails.TrailDifficulty
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

data class BrowseHikesQuery(
    val trailName: String? = null,
    val date: LocalDate? = null,
    val difficulty: TrailDifficulty? = null,
    val includeFull: Boolean = true,
    val viewerId: UUID? = null
)

data class RegisterHikerQuery(
    val invitationCode: String,
    val email: String,
    val password: String,
    val fullName: String,
    val telephone: String,
    val address: String,
    val birthDate: LocalDate,
    val emergencyContactName: String,
    val emergencyContactPhone: String,
    val skillLevel: SkillLevel,
    val waiverAccepted: Boolean,
    val guardianName: String? = null,
    val guardianAcceptedWaiver: Boolean = false
)

data class SignUpForHikeQuery(val hikerId: UUID, val hikeId: UUID)

data class CancelSignUpQuery(val hikerId: UUID, val registrationId: UUID)

data class UpdateHikerProfileQuery(
    val actorId: UUID,
    val hikerId: UUID,
    val fullName: String,
    val telephone: String,
    val address: String,
    val emergencyContactName: String,
    val emergencyContactPhone: String,
    val skillLevel: SkillLevel
)

data class UpdateMembershipStatusQuery(
    val administratorId: UUID,
    val hikerId: UUID,
    val status: MembershipStatus
)

data class ApproveOrganizerQuery(
    val administratorId: UUID,
    val hikerId: UUID,
    val certificateNumber: String,
    val issueDate: LocalDate,
    val expirationDate: LocalDate,
    val maximumDifficulty: TrailDifficulty
)

data class CloseHikeQuery(val hikeId: UUID, val actorId: String = "SYSTEM")

data class SendHikeReminderQuery(val hikeId: UUID)

data class CreateHikeQuery(
    val organizerId: UUID,
    val title: String,
    val description: String,
    val trailId: String,
    val startAt: OffsetDateTime,
    val plannedDurationMinutes: Int,
    val registrationDeadline: OffsetDateTime,
    val capacity: Int,
    val meetingLat: Double? = null,
    val meetingLon: Double? = null
)

data class CancelHikeQuery(
    val hikeId: UUID,
    val actorId: UUID,
    val reason: String
)

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/application/dtos/results/Results.kt`

```kotlin
package ca.uottawa.seg3102.carhms.application.dtos.results

import ca.uottawa.seg3102.carhms.domain.hikes.HikeStatus
import ca.uottawa.seg3102.carhms.domain.registrations.RegistrationStatus
import ca.uottawa.seg3102.carhms.domain.trails.TrailDifficulty
import java.time.OffsetDateTime
import java.util.UUID

data class HikeSummaryDto(
    val id: UUID,
    val title: String,
    val trailName: String,
    val difficulty: TrailDifficulty,
    val startsAt: OffsetDateTime,
    val organizerName: String,
    val availablePlaces: Int,
    val status: HikeStatus,
    val eligibleForCurrentHiker: Boolean?
)

data class RegistrationResultDto(
    val registrationId: UUID,
    val status: RegistrationStatus,
    val waitlistPosition: Int?
)

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/application/queries/ApplicationQueries.kt`

```kotlin
package ca.uottawa.seg3102.carhms.application.queries

import ca.uottawa.seg3102.carhms.application.dtos.queries.BrowseHikesQuery
import ca.uottawa.seg3102.carhms.application.usecases.BrowseHikes
import ca.uottawa.seg3102.carhms.application.usecases.CloseHike
import ca.uottawa.seg3102.carhms.application.usecases.SendHikeReminder
import ca.uottawa.seg3102.carhms.application.dtos.queries.CloseHikeQuery
import ca.uottawa.seg3102.carhms.application.dtos.queries.SendHikeReminderQuery
import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.registrations.*
import ca.uottawa.seg3102.carhms.domain.reporting.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import ca.uottawa.seg3102.carhms.domain.common.TimeProvider
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

data class HikeView(val id:UUID,val title:String,val description:String,val organizerId:UUID,
    val organizerName:String,val trailId:String,val trailName:String,val difficulty:String,
    val startsAt:OffsetDateTime,val deadline:OffsetDateTime,val durationMinutes:Int,
    val capacity:Int,val places:Int,val status:String,val meetingLat:Double?,val meetingLon:Double?,
    val cancellationReason:String?,val eligible:Boolean?)
data class RegistrationView(val id:UUID,val hikeId:UUID,val hikeTitle:String,val startsAt:OffsetDateTime,
    val status:String,val registeredAt:OffsetDateTime,val waitPosition:Int?)
data class MemberView(val id:UUID,val email:String,val fullName:String,val telephone:String,
    val address:String,val birthDate:LocalDate,val emergencyContactName:String,val emergencyContactPhone:String,
    val skillLevel:String,val membership:String,val certificateNumber:String?,val certificateExpires:LocalDate?)
data class TrailView(val id:String,val name:String,val difficulty:String,val season:String,
    val lat:Double?,val lon:Double?,val geometry:String?,val meetingPoint:String)

@Service
class ApplicationQueries(private val hikes:HikeFacade,private val registrations:RegistrationFacade,
    private val members:MemberFacade,private val trails:TrailRepository,
    private val reports:ReportingFacade,private val clock:TimeProvider) {
    fun trailList():List<TrailView> = trails.findAll().filter { it.hikingAllowed }.map { trail ->
        TrailView(trail.id,trail.name,trail.difficulty.name,trail.season.name,trail.lat,trail.lon,trail.geojson,trail.meetingPoint)
    }
    private fun view(hike:Hike,viewer:UUID?):HikeView {
        val trail = trails.findById(hike.trailId) ?: throw IllegalArgumentException("Sentier manquant")
        val organizer=members.get(hike.organizerId)
        val eligible=viewer?.let { id ->
            val m=members.get(id)
            m.membership==MembershipStatus.ACTIVE && trail.difficulty.ordinal<=m.skillLevel.ordinal+1
        }
        return HikeView(hike.id,hike.title,hike.description,hike.organizerId,organizer.fullName,
            hike.trailId,trail.name,trail.difficulty.name,hike.startAt,hike.deadline,hike.durationMinutes,
            hike.capacity,registrations.freePlaces(hike),hike.status.name,hike.meetingLat?:trail.lat,
            hike.meetingLon?:trail.lon,hike.cancellationReason,eligible)
    }
    fun browse(viewer:UUID?,includeAll:Boolean=false):List<HikeView> = hikes.all().filter { h ->
        includeAll || ((h.status==HikeStatus.OPEN||h.status==HikeStatus.FULL) && h.startAt.isAfter(clock.now()))
    }.map { view(it,viewer) }
    fun one(id:UUID, viewer:UUID?, includeAll:Boolean=false):HikeView {
        val hike=hikes.get(id)
        if (!includeAll && hike.status!=HikeStatus.OPEN && hike.status!=HikeStatus.FULL)
            throw IllegalArgumentException("Randonnée non publique")
        return view(hike,viewer)
    }
    fun ownHikes(id:UUID):List<HikeView> = hikes.all().filter { it.organizerId==id }.map { view(it,id) }
    fun ownRegistrations(id:UUID):List<RegistrationView> = hikes.all().flatMap { hike ->
        val waiting=registrations.waiting(hike.id)
        registrations.forHike(hike.id).filter { it.hikerId==id }.map { reg ->
            RegistrationView(reg.id,hike.id,hike.title,hike.startAt,reg.status.name,reg.registeredAt,
                if(reg.status==RegistrationStatus.WAITLISTED) waiting.indexOfFirst { it.id==reg.id }+1 else null)
        }
    }
    fun profile(id:UUID):MemberView {
        val m=members.get(id)
        return MemberView(m.id,m.email,m.fullName,m.telephone,m.address,m.birthDate,
            m.emergencyName,m.emergencyPhone,m.skillLevel.name,m.membership.name,
            m.certificate?.number,m.certificate?.expiresAt)
    }
    fun report(trailId:String,from:LocalDate,to:LocalDate):TrailUsage = reports.usage(trailId,from,to)
}

@Service
class HikeScheduling(private val hikes:HikeFacade,private val clock:TimeProvider,
    private val closer:CloseHike,private val reminder:SendHikeReminder) {
    fun closeEligible():Int {
        var count=0
        hikes.all().filter { (it.status==HikeStatus.OPEN||it.status==HikeStatus.FULL) && !it.deadline.isAfter(clock.now()) }
            .forEach { try { closer.close(CloseHikeQuery(it.id));count++ } catch (_:Exception) {} }
        hikes.all().filter { it.status!=HikeStatus.CANCELLED && it.status!=HikeStatus.COMPLETED && it.startAt.isBefore(clock.now()) }
            .forEach { try { hikes.markCompleted(it.id) } catch (_:Exception) {} }
        return count
    }
    fun upcomingTomorrow():List<UUID> = hikes.all().filter {
        it.status!=HikeStatus.CANCELLED && it.startAt.toLocalDate()==clock.now().toLocalDate().plusDays(1)
    }.map { it.id }
    fun sendOne(hikeId:UUID):Int = reminder.send(SendHikeReminderQuery(hikeId))
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/application/services/Administration.kt`

```kotlin
package ca.uottawa.seg3102.carhms.application.services

import ca.uottawa.seg3102.carhms.application.dtos.queries.*
import ca.uottawa.seg3102.carhms.application.queries.ApplicationQueries
import ca.uottawa.seg3102.carhms.application.queries.HikeScheduling
import ca.uottawa.seg3102.carhms.application.queries.MemberView
import ca.uottawa.seg3102.carhms.application.usecases.UpdateHiker
import ca.uottawa.seg3102.carhms.domain.members.MembershipStatus
import ca.uottawa.seg3102.carhms.domain.trails.TrailDifficulty
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.UUID

data class OutboxStatus(val id:Long,val recipient:String,val subject:String,val attempts:Int,
    val sentAt:String?,val lastError:String?)
interface AdministrationPort {
    fun memberIds():List<UUID>
    fun createInvitation(code:String)
    fun outbox():List<OutboxStatus>
    fun syncTrails():Int
    fun simulateWeatherOutage(enabled:Boolean)
}

@Service
class AdministrationService(private val queries:ApplicationQueries,private val update:UpdateHiker,
    private val jobs:HikeScheduling,private val infrastructure:AdministrationPort) {
    fun members():List<MemberView> = infrastructure.memberIds().map { queries.profile(it) }
    @Transactional
    fun membership(actorId:UUID,id:UUID,status:MembershipStatus) =
        update.updateMembershipStatus(UpdateMembershipStatusQuery(actorId,id,status))
    @Transactional
    fun approve(actorId:UUID,id:UUID,number:String,issued:LocalDate,expires:LocalDate,difficulty:TrailDifficulty) =
        update.approveOrganizer(ApproveOrganizerQuery(actorId,id,number,issued,expires,difficulty))
    @Transactional
    fun invite(code:String):String {
        require(code.matches(Regex("[A-Z0-9-]{8,80}"))) { "Code d'invitation invalide" }
        infrastructure.createInvitation(code); return code
    }
    fun report(trailId:String,from:LocalDate,to:LocalDate) = queries.report(trailId,from,to)
    fun hikes(actorId:UUID) = queries.browse(actorId,true)
    fun close() = jobs.closeEligible()
    fun reminders():List<Map<String,String>> = jobs.upcomingTomorrow().map { id ->
        try { mapOf("id" to id.toString(),"rappels" to jobs.sendOne(id).toString()) }
        catch(e:Exception) { mapOf("id" to id.toString(),"erreur" to (e.message?:"échec")) }
    }
    fun sync():Int = infrastructure.syncTrails()
    fun weatherOutage(enabled:Boolean) = infrastructure.simulateWeatherOutage(enabled)
    fun outbox() = infrastructure.outbox()
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/application/services/Services.kt`

```kotlin
package ca.uottawa.seg3102.carhms.application.services

import ca.uottawa.seg3102.carhms.domain.notifications.EmailMessage
import ca.uottawa.seg3102.carhms.domain.notifications.Forecast
import java.util.UUID

// Ports pour les services externes. Le livrable 2 utilise des doubles en tests.
fun interface EmailService { fun enqueue(message: EmailMessage) }
fun interface WeatherService { fun forecast(trailId: String): Forecast? }
fun interface CredentialService { fun register(memberId: UUID, rawPassword: String) }

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/application/usecases/UseCases.kt`

```kotlin
package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.queries.*
import ca.uottawa.seg3102.carhms.application.dtos.results.*
import java.util.UUID

interface BrowseHikes {
    fun browse(query: BrowseHikesQuery): List<HikeSummaryDto>
}

interface RegisterHiker {
    fun register(query: RegisterHikerQuery): UUID
}

interface SignUpForHike {
    fun signUp(query: SignUpForHikeQuery): RegistrationResultDto
}

interface CancelSignUp {
    fun cancel(query: CancelSignUpQuery)
}

interface UpdateHiker {
    fun updateProfile(query: UpdateHikerProfileQuery)
    fun updateMembershipStatus(query: UpdateMembershipStatusQuery)
    fun approveOrganizer(query: ApproveOrganizerQuery)
}

interface CloseHike {
    fun close(query: CloseHikeQuery)
}

interface SendHikeReminder {
    fun send(query: SendHikeReminderQuery): Int
}

interface CreateHike {
    fun create(query: CreateHikeQuery): UUID
}

interface CancelHike {
    fun cancel(query: CancelHikeQuery)
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/application/usecases/implementation/UseCasesImpl.kt`

```kotlin
package ca.uottawa.seg3102.carhms.application.usecases.implementation

import ca.uottawa.seg3102.carhms.application.dtos.queries.*
import ca.uottawa.seg3102.carhms.application.dtos.results.*
import ca.uottawa.seg3102.carhms.application.services.*
import ca.uottawa.seg3102.carhms.application.usecases.*
import ca.uottawa.seg3102.carhms.domain.common.*
import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.identity.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.notifications.*
import ca.uottawa.seg3102.carhms.domain.registrations.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import java.util.UUID
import org.springframework.transaction.annotation.Transactional

class BrowseHikesImpl(
    private val hikes: HikeFacade, private val trails: TrailFacade,
    private val registrations: RegistrationFacade, private val members: MemberFacade
) : BrowseHikes {
    override fun browse(query: BrowseHikesQuery): List<HikeSummaryDto> = hikes.all()
        .asSequence()
        .filter { it.status == HikeStatus.OPEN || (query.includeFull && it.status == HikeStatus.FULL) }
        .filter { query.date == null || it.startAt.toLocalDate() == query.date }
        .filter { query.trailName == null || trails.get(it.trailId).name.contains(query.trailName, ignoreCase = true) }
        .filter { query.difficulty == null || trails.get(it.trailId).difficulty == query.difficulty }
        .sortedBy { it.startAt }
        .map { hike ->
            val trail = trails.get(hike.trailId)
            HikeSummaryDto(hike.id, hike.title, trail.name, trail.difficulty,
                hike.startAt, members.get(hike.organizerId).fullName,
                registrations.freePlaces(hike), hike.status,
                query.viewerId?.let { id ->
                    val viewer = members.get(id)
                    viewer.membership == MembershipStatus.ACTIVE &&
                        trail.difficulty.ordinal <= viewer.skillLevel.ordinal + 1
                })
        }.toList()
}

class RegisterHikerImpl(private val members: MemberFacade, private val credentials: CredentialService) : RegisterHiker {
    @Transactional
    override fun register(query: RegisterHikerQuery): UUID {
        ensure(query.password.length >= 8, "Mot de passe trop court")
        val id = members.register(
            NewMember(query.email, query.fullName, query.telephone, query.address,
                query.birthDate, query.emergencyContactName, query.emergencyContactPhone, query.skillLevel),
            query.invitationCode, query.waiverAccepted, query.guardianName, query.guardianAcceptedWaiver)
        credentials.register(id, query.password)
        return id
    }
}

class SignUpForHikeImpl(
    private val registrations: RegistrationFacade, private val members: MemberFacade,
    private val email: EmailService, private val notifications: NotificationFacade
) : SignUpForHike {
    @Transactional
    override fun signUp(query: SignUpForHikeQuery): RegistrationResultDto {
        val enrollment = registrations.signUp(query.hikerId, query.hikeId)
        val message = EmailMessage(members.get(query.hikerId).email, "Inscription à une randonnée",
            if (enrollment.waitlistPosition == null) "Votre inscription est confirmée."
            else "Position dans la liste d'attente : ${enrollment.waitlistPosition}")
        notifications.requested(query.hikeId, message)
        runCatching { email.enqueue(message) } // Publication d’événement préalable : livraison asynchrone ultérieure
        return RegistrationResultDto(enrollment.registration.id, enrollment.registration.status, enrollment.waitlistPosition)
    }
}

class CancelSignUpImpl(
    private val registrations: RegistrationFacade, private val members: MemberFacade,
    private val email: EmailService, private val notifications: NotificationFacade
) : CancelSignUp {
    @Transactional
    override fun cancel(query: CancelSignUpQuery) {
        val outcome = registrations.cancel(query.hikerId, query.registrationId)
        outcome.promoted?.let { promoted ->
            val message = EmailMessage(members.get(promoted.hikerId).email,
                "Place confirmée", "Une place s'est libérée : votre inscription est confirmée.")
            notifications.requested(promoted.hikeId, message)
            runCatching { email.enqueue(message) } // Publication d’événement préalable : livraison asynchrone ultérieure
        }
    }
}

class UpdateHikerImpl(private val members: MemberFacade) : UpdateHiker {
    override fun updateProfile(query: UpdateHikerProfileQuery) = members.updateProfile(
        query.actorId, query.hikerId, query.fullName, query.telephone, query.address,
        query.emergencyContactName, query.emergencyContactPhone, query.skillLevel)

    override fun updateMembershipStatus(query: UpdateMembershipStatusQuery) =
        members.setMembership(query.administratorId, query.hikerId, query.status)

    override fun approveOrganizer(query: ApproveOrganizerQuery) = members.approve(
        query.administratorId, query.hikerId,
        OrganizerCertificate(query.certificateNumber, query.issueDate, query.expirationDate, query.maximumDifficulty))
}

class CloseHikeImpl(private val hikes: HikeFacade) : CloseHike {
    override fun close(query: CloseHikeQuery) = hikes.close(query.hikeId, query.actorId)
}

class SendHikeReminderImpl(
    private val hikes: HikeFacade, private val registrations: RegistrationFacade,
    private val members: MemberFacade, private val trails: TrailFacade,
    private val weather: WeatherService, private val email: EmailService,
    private val notifications: NotificationFacade, private val clock: TimeProvider
) : SendHikeReminder {
    override fun send(query: SendHikeReminderQuery): Int {
        val hike = hikes.get(query.hikeId)
        ensure(hike.status != HikeStatus.CANCELLED, "Randonnée annulée")
        ensure(hike.startAt.toLocalDate() == clock.now().toLocalDate().plusDays(1), "Rappel seulement la veille")
        val trail = trails.get(hike.trailId)
        val forecast = runCatching { weather.forecast(hike.trailId) }.getOrNull()
        val warning = if (forecast?.rainExpected == true || forecast?.snowExpected == true)
            " Attention : pluie ou neige prévue." else ""
        for (registration in registrations.confirmed(hike.id)) {
            val message = EmailMessage(members.get(registration.hikerId).email,
                "Rappel : ${hike.title}",
                "Randonnée ${hike.title} le ${hike.startAt}, sentier ${trail.name}, départ ${trail.meetingPoint}.$warning")
            notifications.requested(hike.id, message)
            runCatching { email.enqueue(message) } // Publication d’événement préalable : livraison asynchrone ultérieure
        }
        return registrations.confirmed(hike.id).size
    }
}

class CreateHikeImpl(private val hikes: HikeFacade) : CreateHike {
    override fun create(query: CreateHikeQuery): UUID = hikes.create(
        NewHike(query.organizerId, query.title, query.description, query.trailId,
            query.startAt, query.plannedDurationMinutes, query.registrationDeadline, query.capacity, query.meetingLat, query.meetingLon))
}

class CancelHikeImpl(
    private val hikes: HikeFacade, private val registrations: RegistrationFacade,
    private val members: MemberFacade, private val email: EmailService,
    private val notifications: NotificationFacade
) : CancelHike {
    @Transactional
    override fun cancel(query: CancelHikeQuery) {
        hikes.cancel(query.hikeId, query.actorId, query.reason)
        val affected = registrations.forHike(query.hikeId).filter { it.status != RegistrationStatus.CANCELLED }
        registrations.cancelAll(query.hikeId)
        for (registration in affected) {
            val message = EmailMessage(members.get(registration.hikerId).email,
                "Randonnée annulée", "La randonnée est annulée. Motif : ${query.reason}")
            notifications.requested(query.hikeId, message)
            runCatching { email.enqueue(message) } // Publication d’événement préalable : livraison asynchrone ultérieure
        }
    }
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/domain/common/Domain.kt`

```kotlin
package ca.uottawa.seg3102.carhms.domain.common

import java.time.OffsetDateTime
import java.util.UUID

class DomainRuleException(message: String) : IllegalArgumentException(message)

interface DomainEvent {
    val aggregateId: UUID
    val actorId: String
    val occurredAt: OffsetDateTime
}

fun interface DomainEventPublisher { fun publish(event: DomainEvent) }
fun interface TimeProvider { fun now(): OffsetDateTime }

fun ensure(condition: Boolean, message: String) {
    if (!condition) throw DomainRuleException(message)
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/domain/hikes/HikeStatus.kt`

```kotlin
package ca.uottawa.seg3102.carhms.domain.hikes

enum class HikeStatus { OPEN, FULL, CLOSED, CANCELLED, COMPLETED }

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/domain/hikes/Hikes.kt`

```kotlin
package ca.uottawa.seg3102.carhms.domain.hikes

import ca.uottawa.seg3102.carhms.domain.common.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import ca.uottawa.seg3102.carhms.domain.identity.*
import java.time.OffsetDateTime
import java.util.UUID

// Entité racine de l'agrégat randonnée.
data class Hike(
    val id: UUID, val organizerId: UUID, val title: String, val description: String,
    val trailId: String, val startAt: OffsetDateTime, val durationMinutes: Int,
    val deadline: OffsetDateTime, val capacity: Int,
    var status: HikeStatus = HikeStatus.OPEN,
    var cancellationReason: String? = null,
    val meetingLat: Double? = null, val meetingLon: Double? = null
)

data class NewHike(val organizerId: UUID, val title: String, val description: String,
                   val trailId: String, val startAt: OffsetDateTime, val durationMinutes: Int,
                   val deadline: OffsetDateTime, val capacity: Int,
    val meetingLat: Double? = null, val meetingLon: Double? = null)

interface HikeFactory { fun create(data: NewHike): Hike }
interface HikeRepository {
    fun byId(id: UUID): Hike?
    fun all(): List<Hike>
    fun save(hike: Hike)
}

sealed interface HikeEvent : DomainEvent

data class HikeChanged(
    override val aggregateId: UUID, override val actorId: String,
    override val occurredAt: OffsetDateTime, val change: HikeStatus
) : HikeEvent

class HikeFacade(
    private val hikes: HikeRepository, private val factory: HikeFactory,
    private val trails: TrailFacade, private val members: MemberFacade,
    private val identity: IdentityFacade, private val events: DomainEventPublisher,
    private val clock: TimeProvider
) {
    fun get(id: UUID): Hike = requireNotNull(hikes.byId(id)) { "Randonnée inconnue" }
    fun all() = hikes.all()

    fun create(data: NewHike): UUID {
        identity.require(data.organizerId, Role.ORGANIZER, Role.ADMINISTRATOR)
        val organizer = members.get(data.organizerId)
        ensure(organizer.membership == MembershipStatus.ACTIVE, "Adhésion inactive")
        val cert = organizer.certificate ?: throw DomainRuleException("Certification manquante")
        ensure(cert.validAt(data.startAt.toLocalDate()), "Certification invalide")
        val trail = trails.get(data.trailId)
        ensure(trail.hikingAllowed && trail.availableAt(data.startAt.toLocalDate()), "Sentier non admissible")
        ensure(cert.maximumDifficulty.ordinal >= trail.difficulty.ordinal, "Niveau d'organisateur insuffisant")
        ensure(data.title.isNotBlank() && data.description.isNotBlank() && data.capacity > 0 && data.durationMinutes > 0, "Informations invalides")
        ensure(data.startAt.isAfter(clock.now()) && data.deadline.isAfter(clock.now()) && data.deadline.isBefore(data.startAt), "Dates invalides")
        ensure(!data.deadline.isBefore(data.startAt.minusDays(14)), "Date limite trop éloignée")
        ensure((data.meetingLat == null) == (data.meetingLon == null), "Coordonnées de rencontre incomplètes")
        ensure(data.meetingLat == null || (data.meetingLat in -90.0..90.0 && data.meetingLon!! in -180.0..180.0), "Coordonnées invalides")
        val hike = factory.create(data)
        hikes.save(hike)
        events.publish(HikeChanged(hike.id, data.organizerId.toString(), clock.now(), HikeStatus.OPEN))
        return hike.id
    }

    fun changeStatus(id: UUID, status: HikeStatus, actor: String) {
        val hike = get(id)
        if (hike.status == status) return
        hike.status = status
        hikes.save(hike)
        events.publish(HikeChanged(id, actor, clock.now(), status))
    }

    fun close(id: UUID, actor: String) {
        val hike = get(id)
        ensure(!clock.now().isBefore(hike.deadline), "Date limite non atteinte")
        if (hike.status == HikeStatus.OPEN || hike.status == HikeStatus.FULL) changeStatus(id, HikeStatus.CLOSED, actor)
    }

    fun markCompleted(id: UUID) {
        val hike = get(id)
        ensure(clock.now().isAfter(hike.startAt), "Randonnée encore à venir")
        if (hike.status != HikeStatus.CANCELLED) changeStatus(id, HikeStatus.COMPLETED, "SYSTEM")
    }

    fun cancel(id: UUID, actorId: UUID, reason: String) {
        val hike = get(id)
        ensure(reason.isNotBlank(), "Motif requis")
        ensure(clock.now().isBefore(hike.startAt), "Randonnée déjà commencée")
        ensure(hike.status != HikeStatus.CANCELLED, "Randonnée déjà annulée")
        if (hike.organizerId != actorId) identity.require(actorId, Role.ADMINISTRATOR)
        else identity.require(actorId, Role.ORGANIZER, Role.ADMINISTRATOR)
        hike.cancellationReason = reason
        changeStatus(id, HikeStatus.CANCELLED, actorId.toString())
    }
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/domain/identity/Identity.kt`

```kotlin
package ca.uottawa.seg3102.carhms.domain.identity

import ca.uottawa.seg3102.carhms.domain.common.ensure
import java.util.UUID

enum class Role { HIKER, ORGANIZER, ADMINISTRATOR }

data class UserPermissions(val id: UUID, val roles: Set<Role>, val authenticated: Boolean = true)

interface IdentityDirectory {
    fun findActor(id: UUID): UserPermissions?
    fun grant(id: UUID, role: Role)
}

class IdentityFacade(private val directory: IdentityDirectory) {
    fun grant(id: UUID, role: Role) = directory.grant(id, role)
    fun require(id: UUID, vararg allowed: Role) {
        val actor = directory.findActor(id)
        ensure(actor?.authenticated == true && allowed.any { it in actor.roles }, "Accès refusé")
    }
    fun requireOwnerOrAdmin(actorId: UUID, ownerId: UUID) {
        if (actorId == ownerId) require(actorId, Role.HIKER, Role.ORGANIZER, Role.ADMINISTRATOR)
        else require(actorId, Role.ADMINISTRATOR)
    }
    fun isAuthenticated(id: UUID) = directory.findActor(id)?.authenticated == true
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/domain/members/MemberEnums.kt`

```kotlin
package ca.uottawa.seg3102.carhms.domain.members

enum class SkillLevel { BEGINNER, INTERMEDIATE, ADVANCED, EXPERT }
enum class MembershipStatus { ACTIVE, EXPIRED, SUSPENDED }

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/domain/members/Members.kt`

```kotlin
package ca.uottawa.seg3102.carhms.domain.members

import ca.uottawa.seg3102.carhms.domain.common.*
import ca.uottawa.seg3102.carhms.domain.identity.*
import ca.uottawa.seg3102.carhms.domain.trails.TrailDifficulty
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

data class OrganizerCertificate(
    val number: String,
    val issuedAt: LocalDate,
    val expiresAt: LocalDate,
    val maximumDifficulty: TrailDifficulty
) {
    fun validAt(date: LocalDate) = !date.isBefore(issuedAt) && !date.isAfter(expiresAt)
}

// Entité : identité stable, informations modifiables et certification facultative.
data class Member(
    val id: UUID,
    val email: String,
    var fullName: String,
    var telephone: String,
    var address: String,
    val birthDate: LocalDate,
    var emergencyName: String,
    var emergencyPhone: String,
    var skillLevel: SkillLevel,
    var membership: MembershipStatus = MembershipStatus.ACTIVE,
    var certificate: OrganizerCertificate? = null
)

data class NewMember(
    val email: String, val fullName: String, val telephone: String,
    val address: String, val birthDate: LocalDate,
    val emergencyName: String, val emergencyPhone: String, val skill: SkillLevel
)

interface MemberFactory { fun create(data: NewMember): Member }
interface MemberRepository {
    fun byId(id: UUID): Member?
    fun byEmail(email: String): Member?
    fun save(member: Member)
}
interface InvitationCodes { fun consume(code: String): Boolean }

sealed interface MemberEvent : DomainEvent

data class MemberChanged(
    override val aggregateId: UUID, override val actorId: String,
    override val occurredAt: OffsetDateTime, val change: String
) : MemberEvent

class MemberFacade(
    private val members: MemberRepository, private val factory: MemberFactory,
    private val invitations: InvitationCodes, private val identity: IdentityFacade,
    private val events: DomainEventPublisher, private val clock: TimeProvider
) {
    fun get(id: UUID) = requireNotNull(members.byId(id)) { "Randonneur inexistant" }

    fun register(data: NewMember, invitation: String, waiver: Boolean,
                 guardian: String?, guardianWaiver: Boolean): UUID {
        ensure(data.email.contains('@') && data.fullName.isNotBlank(), "Données de membre invalides")
        ensure(members.byEmail(data.email) == null, "Courriel déjà enregistré")
        val age = java.time.Period.between(data.birthDate, clock.now().toLocalDate()).years
        ensure(age >= 0 && waiver, "Décharge obligatoire")
        if (age < 18) ensure(!guardian.isNullOrBlank() && guardianWaiver, "Consentement du tuteur requis")
        ensure(invitations.consume(invitation), "Code d'invitation invalide")
        val member = factory.create(data)
        members.save(member)
        identity.grant(member.id, Role.HIKER)
        events.publish(MemberChanged(member.id, member.id.toString(), clock.now(), "REGISTERED"))
        return member.id
    }

    fun updateProfile(actorId: UUID, memberId: UUID, fullName: String, telephone: String,
                      address: String, emergencyName: String, emergencyPhone: String, skill: SkillLevel) {
        identity.requireOwnerOrAdmin(actorId, memberId)
        ensure(fullName.isNotBlank(), "Nom obligatoire")
        val member = get(memberId)
        member.fullName = fullName; member.telephone = telephone; member.address = address
        member.emergencyName = emergencyName; member.emergencyPhone = emergencyPhone; member.skillLevel = skill
        members.save(member)
        events.publish(MemberChanged(memberId, actorId.toString(), clock.now(), "PROFILE_UPDATED"))
    }

    fun setMembership(actorId: UUID, memberId: UUID, status: MembershipStatus) {
        identity.require(actorId, Role.ADMINISTRATOR)
        val member = get(memberId)
        member.membership = status
        members.save(member)
        events.publish(MemberChanged(memberId, actorId.toString(), clock.now(), "MEMBERSHIP_CHANGED"))
    }

    fun approve(actorId: UUID, memberId: UUID, certificate: OrganizerCertificate) {
        identity.require(actorId, Role.ADMINISTRATOR)
        ensure(!certificate.expiresAt.isBefore(certificate.issuedAt), "Dates de certification invalides")
        val member = get(memberId)
        ensure(member.membership == MembershipStatus.ACTIVE, "Adhésion inactive")
        member.certificate = certificate
        identity.grant(member.id, Role.ORGANIZER)
        members.save(member)
        events.publish(MemberChanged(memberId, actorId.toString(), clock.now(), "ORGANIZER_APPROVED"))
    }
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/domain/notifications/Notifications.kt`

```kotlin
package ca.uottawa.seg3102.carhms.domain.notifications

import ca.uottawa.seg3102.carhms.domain.common.*
import java.time.OffsetDateTime
import java.util.UUID

data class EmailMessage(val recipient: String, val subject: String, val body: String)
data class Forecast(val rainExpected: Boolean = false, val snowExpected: Boolean = false)

data class NotificationRequested(
    override val aggregateId: UUID, override val actorId: String,
    override val occurredAt: OffsetDateTime, val recipient: String
) : DomainEvent

class NotificationFacade(private val publisher: DomainEventPublisher, private val clock: TimeProvider) {
    fun requested(aggregateId: UUID, message: EmailMessage) {
        publisher.publish(NotificationRequested(aggregateId, "SYSTEM", clock.now(), message.recipient))
    }
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/domain/registrations/RegistrationStatus.kt`

```kotlin
package ca.uottawa.seg3102.carhms.domain.registrations

enum class RegistrationStatus { CONFIRMED, WAITLISTED, CANCELLED }

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/domain/registrations/Registrations.kt`

```kotlin
package ca.uottawa.seg3102.carhms.domain.registrations

import ca.uottawa.seg3102.carhms.domain.common.*
import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.identity.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import java.time.OffsetDateTime
import java.util.UUID

data class Registration(
    val id: UUID, val hikerId: UUID, val hikeId: UUID,
    val registeredAt: OffsetDateTime, var status: RegistrationStatus
)

interface RegistrationFactory {
    fun create(hikerId: UUID, hikeId: UUID, at: OffsetDateTime, status: RegistrationStatus): Registration
}
interface RegistrationRepository {
    fun byId(id: UUID): Registration?
    fun forHike(hikeId: UUID): List<Registration>
    fun save(registration: Registration)
}

sealed interface RegistrationEvent : DomainEvent

data class RegistrationChanged(
    override val aggregateId: UUID, override val actorId: String,
    override val occurredAt: OffsetDateTime, val change: RegistrationStatus
) : RegistrationEvent

data class Enrollment(val registration: Registration, val waitlistPosition: Int?)
data class CancelOutcome(val cancelled: Registration, val promoted: Registration?)

class RegistrationFacade(
    private val registrations: RegistrationRepository, private val factory: RegistrationFactory,
    private val hikes: HikeFacade, private val members: MemberFacade, private val trails: TrailFacade,
    private val identity: IdentityFacade, private val events: DomainEventPublisher,
    private val clock: TimeProvider
) {
    fun forHike(hikeId: UUID) = registrations.forHike(hikeId).sortedWith(compareBy({ it.registeredAt }, { it.id }))
    fun confirmed(hikeId: UUID) = forHike(hikeId).filter { it.status == RegistrationStatus.CONFIRMED }
    fun waiting(hikeId: UUID) = forHike(hikeId).filter { it.status == RegistrationStatus.WAITLISTED }
    fun freePlaces(hike: Hike) = (hike.capacity - confirmed(hike.id).size).coerceAtLeast(0)

    fun signUp(hikerId: UUID, hikeId: UUID): Enrollment {
        identity.require(hikerId, Role.HIKER, Role.ORGANIZER, Role.ADMINISTRATOR)
        val hike = hikes.get(hikeId)
        val member = members.get(hikerId)
        ensure(member.membership == MembershipStatus.ACTIVE, "Adhésion inactive")
        ensure(clock.now().isBefore(hike.deadline), "Date limite dépassée")
        ensure(hike.status == HikeStatus.OPEN || hike.status == HikeStatus.FULL, "Randonnée non accessible")
        ensure(trails.get(hike.trailId).difficulty.ordinal <= member.skillLevel.ordinal + 1, "Difficulté excessive")
        ensure(forHike(hikeId).none { it.hikerId == hikerId && it.status != RegistrationStatus.CANCELLED }, "Déjà inscrit")
        val confirmedCount = confirmed(hikeId).size
        val status = if (confirmedCount < hike.capacity) RegistrationStatus.CONFIRMED else RegistrationStatus.WAITLISTED
        val registration = factory.create(hikerId, hikeId, clock.now(), status)
        registrations.save(registration)
        events.publish(RegistrationChanged(registration.id, hikerId.toString(), clock.now(), status))
        if (status == RegistrationStatus.CONFIRMED && confirmedCount + 1 == hike.capacity)
            hikes.changeStatus(hikeId, HikeStatus.FULL, "SYSTEM")
        return Enrollment(registration, if (status == RegistrationStatus.WAITLISTED) waiting(hikeId).indexOfFirst { it.id == registration.id } + 1 else null)
    }

    fun cancel(hikerId: UUID, registrationId: UUID): CancelOutcome {
        identity.require(hikerId, Role.HIKER, Role.ORGANIZER, Role.ADMINISTRATOR)
        val registration = requireNotNull(registrations.byId(registrationId)) { "Inscription inconnue" }
        ensure(registration.hikerId == hikerId, "Inscription d'un autre membre")
        val hike = hikes.get(registration.hikeId)
        ensure(clock.now().isBefore(hike.deadline), "Date limite dépassée")
        ensure(registration.status != RegistrationStatus.CANCELLED, "Déjà annulée")
        val previouslyConfirmed = registration.status == RegistrationStatus.CONFIRMED
        registration.status = RegistrationStatus.CANCELLED
        registrations.save(registration)
        events.publish(RegistrationChanged(registration.id, hikerId.toString(), clock.now(), RegistrationStatus.CANCELLED))
        var promoted: Registration? = null
        if (previouslyConfirmed) {
            promoted = waiting(hike.id).firstOrNull()
            if (promoted != null) {
                promoted.status = RegistrationStatus.CONFIRMED
                registrations.save(promoted)
                events.publish(RegistrationChanged(promoted.id, "SYSTEM", clock.now(), RegistrationStatus.CONFIRMED))
            } else if (hike.status == HikeStatus.FULL) hikes.changeStatus(hike.id, HikeStatus.OPEN, "SYSTEM")
        }
        return CancelOutcome(registration, promoted)
    }

    fun cancelAll(hikeId: UUID) {
        for (registration in forHike(hikeId).filter { it.status != RegistrationStatus.CANCELLED }) {
            registration.status = RegistrationStatus.CANCELLED
            registrations.save(registration)
            events.publish(RegistrationChanged(registration.id, "SYSTEM", clock.now(), RegistrationStatus.CANCELLED))
        }
    }
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/domain/reporting/Reporting.kt`

```kotlin
package ca.uottawa.seg3102.carhms.domain.reporting

import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.registrations.*
import java.time.LocalDate

data class TrailUsage(val trailId: String, val hikes: Int, val confirmedRegistrations: Int, val cancelledHikes: Int)

class ReportingFacade(private val hikes: HikeRepository, private val registrations: RegistrationRepository) {
    fun usage(trailId: String, from: LocalDate, to: LocalDate): TrailUsage {
        require(!to.isBefore(from)) { "Période invalide" }
        val matched = hikes.all().filter { it.trailId == trailId && !it.startAt.toLocalDate().isBefore(from) && !it.startAt.toLocalDate().isAfter(to) }
        return TrailUsage(trailId, matched.size,
            matched.sumOf { hike -> registrations.forHike(hike.id).count { it.status == RegistrationStatus.CONFIRMED } },
            matched.count { it.status == HikeStatus.CANCELLED })
    }
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/domain/trails/TrailDifficulty.kt`

```kotlin
package ca.uottawa.seg3102.carhms.domain.trails

enum class TrailDifficulty { EASY, MODERATE, DIFFICULT, VERY_DIFFICULT }

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/domain/trails/Trails.kt`

```kotlin
package ca.uottawa.seg3102.carhms.domain.trails

import java.time.LocalDate

enum class TrailSeason { YEAR_ROUND, SUMMER, WINTER }

data class Trail(
    val id: String,
    val name: String,
    val difficulty: TrailDifficulty,
    val hikingAllowed: Boolean,
    val season: TrailSeason,
    val meetingPoint: String,
    val lat: Double? = null, val lon: Double? = null,
    val geojson: String? = null
) {
    // Règle illustrative : à adapter à la disponibilité exacte publiée par la CCN.
    fun availableAt(date: LocalDate): Boolean = when (season) {
        TrailSeason.YEAR_ROUND -> true
        TrailSeason.SUMMER -> date.monthValue in 5..10
        TrailSeason.WINTER -> date.monthValue in 1..3 || date.monthValue == 12
    }
}

interface TrailRepository {
    fun findById(id: String): Trail?
    fun findAll(): List<Trail>
}

class TrailFacade(private val repository: TrailRepository) {
    fun get(id: String): Trail = requireNotNull(repository.findById(id)) { "Sentier inconnu" }
    fun findByName(name: String): List<Trail> = repository.findAll().filter {
        it.name.contains(name, ignoreCase = true)
    }
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/infrastructure/auth/Security.kt`

```kotlin
package ca.uottawa.seg3102.carhms.infrastructure.auth

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.csrf.CookieCsrfTokenRepository
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.*
import org.springframework.security.web.csrf.CsrfToken
import java.util.UUID

@Configuration
@EnableMethodSecurity
class SecurityConfig {
    @Bean fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder(12)

    @Bean fun userDetailsService(db: JdbcTemplate): UserDetailsService = UserDetailsService { email ->
        val rows = db.query("""SELECT m.email,c.password_hash FROM members m
          JOIN user_credentials c ON c.member_id=m.id WHERE lower(m.email)=lower(?)""".trimIndent(),
          {rs,_ -> rs.getString(1) to rs.getString(2)},email)
        val row = rows.firstOrNull() ?: throw org.springframework.security.core.userdetails.UsernameNotFoundException("Compte inconnu")
        val roles = db.query("""SELECT r.role FROM member_roles r
          JOIN members m ON r.member_id=m.id WHERE lower(m.email)=lower(?)""".trimIndent(), {rs,_ -> rs.getString(1)},email)
        User.withUsername(row.first).password(row.second).authorities(*roles.toTypedArray()).build()
    }

    @Bean fun authenticationManager(config: AuthenticationConfiguration): AuthenticationManager = config.authenticationManager

    @Bean fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        val csrf = CookieCsrfTokenRepository.withHttpOnlyFalse()
        csrf.setCookiePath("/")
        http
            .csrf { it.csrfTokenRepository(csrf).csrfTokenRequestHandler(CsrfTokenRequestAttributeHandler()) }
            .authorizeHttpRequests {
                it.requestMatchers("/api/auth/login","/api/auth/csrf","/api/hikers/register").permitAll()
                    .requestMatchers(org.springframework.http.HttpMethod.GET,"/api/hikes","/api/hikes/**","/api/trails","/api/trails/**").permitAll()
                    .anyRequest().authenticated()
            }
            .sessionManagement { it.sessionFixation { fixation -> fixation.migrateSession() } }
            .securityContext { it.securityContextRepository(HttpSessionSecurityContextRepository()) }
            .exceptionHandling {
                it.authenticationEntryPoint { _, response, _ -> response.sendError(401,"Authentification requise") }
                    .accessDeniedHandler { _, response, _ -> response.sendError(403,"Accès refusé") }
            }
            .httpBasic { it.disable() }
            .formLogin { it.disable() }
            .logout { it.disable() }
        return http.build()
    }
}

@Service
class CurrentActor(private val db: JdbcTemplate) {
    fun id(): UUID {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication?.isAuthenticated != true || authentication.name == "anonymousUser")
            throw org.springframework.security.access.AccessDeniedException("Connexion requise")
        return db.query("SELECT id FROM members WHERE lower(email)=lower(?)", {rs,_ -> rs.getObject(1,UUID::class.java)},authentication.name)
            .firstOrNull() ?: throw org.springframework.security.access.AccessDeniedException("Compte inconnu")
    }
}

data class LoginRequest(val email: String, val password: String)
data class ConnectedUser(val id: UUID, val email: String, val name: String, val roles: List<String>)

@RestController
@RequestMapping("/api/auth")
class AuthController(
    private val manager: AuthenticationManager,
    private val actor: CurrentActor,
    private val db: JdbcTemplate
) {
    private val repository = HttpSessionSecurityContextRepository()
    @GetMapping("/csrf") fun csrf(request: HttpServletRequest): Map<String,String> {
        val token = request.getAttribute(CsrfToken::class.java.name) as CsrfToken
        return mapOf("token" to token.token)
    }

    @PostMapping("/login") fun login(@RequestBody body: LoginRequest, request: HttpServletRequest, response: HttpServletResponse): ConnectedUser {
        val auth = manager.authenticate(UsernamePasswordAuthenticationToken(body.email,body.password))
        request.changeSessionIdSafely()
        val context = SecurityContextHolder.createEmptyContext()
        context.authentication = auth
        SecurityContextHolder.setContext(context)
        repository.saveContext(context,request,response)
        return me()
    }
    @GetMapping("/me") fun me(): ConnectedUser {
        val id = actor.id()
        val record = db.query("SELECT email,full_name FROM members WHERE id=?", {rs,_ -> rs.getString(1) to rs.getString(2)},id).first()
        val roles = db.query("SELECT role FROM member_roles WHERE member_id=? ORDER BY role",{rs,_ -> rs.getString(1)},id)
        return ConnectedUser(id,record.first,record.second,roles)
    }
    @PostMapping("/logout") fun logout(request: HttpServletRequest): Map<String,String> {
        request.getSession(false)?.invalidate()
        SecurityContextHolder.clearContext()
        return mapOf("message" to "Déconnecté")
    }
}

private fun HttpServletRequest.changeSessionIdSafely() {
    if (getSession(false)!=null) changeSessionId() else getSession(true)
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/infrastructure/config/DemoData.kt`

```kotlin
package ca.uottawa.seg3102.carhms.infrastructure.config

import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.identity.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.registrations.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import ca.uottawa.seg3102.carhms.infrastructure.external.NccCatalogSync
import ca.uottawa.seg3102.carhms.infrastructure.persistence.JdbcTrailRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID

/** Les comptes et parcours DEMO sont uniquement prévus pour la démonstration pédagogique. */
@Component
class DemoData(
    private val db:JdbcTemplate, private val encoder:PasswordEncoder, private val trails:JdbcTrailRepository,
    private val ncc:NccCatalogSync,
    @Value("\${carhms.demo-seed}") private val demo:Boolean,
    @Value("\${carhms.demo-password}") private val password:String,
    @Value("\${carhms.seed-code}") private val code:String,
    @Value("\${carhms.catalog-sync-on-start}") private val syncOnStart:Boolean,
    @Value("\${DEMO_FALLBACK_TRAILS:true}") private val fallback:Boolean
) {
    private fun id(value:String) = UUID.nameUUIDFromBytes(value.toByteArray(StandardCharsets.UTF_8))
    @EventListener(ApplicationReadyEvent::class)
    fun load() {
        if (!demo) return
        require(password.length>=12 && password!="password") { "DEMO_PASSWORD doit contenir au moins 12 caractères" }
        db.update("INSERT INTO invitation_codes(code) VALUES (?) ON CONFLICT DO NOTHING",code)
        seedMember("admin","admin@cairn.local","Administrateur Démo",setOf(Role.ADMINISTRATOR,Role.ORGANIZER,Role.HIKER),SkillLevel.EXPERT)
        seedMember("organizer","organisateur@cairn.local","Guide Démo",setOf(Role.ORGANIZER,Role.HIKER),SkillLevel.EXPERT)
        seedMember("hiker","randonneur@cairn.local","Randonneur Démo",setOf(Role.HIKER),SkillLevel.INTERMEDIATE)
        seedMember("waiter","attente@cairn.local","Membre Attente",setOf(Role.HIKER),SkillLevel.BEGINNER)
        if(syncOnStart) ncc.sync(300)
        if(fallback) seedFallbackTrails()
        seedHikes()
    }
    private fun seedMember(key:String,email:String,name:String,roles:Set<Role>,skill:SkillLevel) {
        val userId=id(key)
        db.update("""INSERT INTO members(id,email,full_name,telephone,address,birth_date,emergency_name,emergency_phone,skill_level,membership,
            certificate_number,certificate_issued,certificate_expires,certificate_difficulty)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO NOTHING""".trimIndent(),
            userId,email,name,"613-555-0100","Adresse fictive",LocalDate.of(1990,1,1),
            "Contact fictif","613-555-0101",skill.name,MembershipStatus.ACTIVE.name,
            if(Role.ORGANIZER in roles) "DEMO-$key" else null,
            if(Role.ORGANIZER in roles) LocalDate.of(2020,1,1) else null,
            if(Role.ORGANIZER in roles) LocalDate.of(2035,12,31) else null,
            if(Role.ORGANIZER in roles) TrailDifficulty.VERY_DIFFICULT.name else null)
        db.update("INSERT INTO user_credentials(member_id,password_hash) VALUES (?,?) ON CONFLICT DO NOTHING",userId,encoder.encode(password))
        roles.forEach { db.update("INSERT INTO member_roles(member_id,role) VALUES (?,?) ON CONFLICT DO NOTHING",userId,it.name) }
    }
    private fun seedFallbackTrails() {
        trails.save(Trail("DEMO-01","PARCOURS D'ESSAI (non CCN)",TrailDifficulty.EASY,true,TrailSeason.YEAR_ROUND,
            "Point fictif pour tests",45.468,-75.767,"""{"type":"LineString","coordinates":[[-75.767,45.468],[-75.763,45.470],[-75.760,45.472]]}"""),"DEMO")
        trails.save(Trail("DEMO-02","SENTIER TEST (non CCN)",TrailDifficulty.MODERATE,true,TrailSeason.YEAR_ROUND,
            "Point fictif pour tests",45.482,-75.774,"""{"type":"LineString","coordinates":[[-75.774,45.482],[-75.770,45.485],[-75.768,45.487]]}"""),"DEMO")
    }
    private fun seedHikes() {
        val trail=trails.findAll().firstOrNull { it.hikingAllowed && it.season==TrailSeason.YEAR_ROUND }
            ?: trails.findAll().firstOrNull() ?: return
        val tomorrow=LocalDate.now(ZoneId.of("America/Toronto")).plusDays(1)
        val start=tomorrow.atTime(15,0).atZone(ZoneId.of("America/Toronto")).toOffsetDateTime()
        val now=OffsetDateTime.now(ZoneId.of("America/Toronto"))
        val organizer=id("organizer")
        fun saveHike(key:String,title:String,capacity:Int,deadline:OffsetDateTime,status:HikeStatus,startTime:OffsetDateTime) {
            db.update("""INSERT INTO hikes(id,organizer_id,title,description,trail_id,starts_at,duration_minutes,deadline,capacity,status,meeting_lat,meeting_lon)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO NOTHING""".trimIndent(),
                id(key),organizer,title,"Randonnée créée pour la démonstration du Livrable 3.",trail.id,startTime,120,deadline,capacity,status.name,trail.lat,trail.lon)
        }
        saveHike("open-hike","Randonnée découverte",2,now.plusHours(2),HikeStatus.OPEN,start)
        saveHike("full-hike","Randonnée avec liste d'attente",1,now.plusHours(2),HikeStatus.FULL,start.plusHours(1))
        saveHike("closable-hike","Randonnée à fermer (simulation)",4,now.minusMinutes(15),HikeStatus.OPEN,start.plusHours(2))
        db.update("""INSERT INTO registrations(id,hiker_id,hike_id,registered_at,status) VALUES(?,?,?,?,?)
                ON CONFLICT DO NOTHING""".trimIndent(),id("confirmed-demo"),organizer,id("full-hike"),now.minusMinutes(25),RegistrationStatus.CONFIRMED.name)
    }
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/infrastructure/config/DomainWiring.kt`

```kotlin
package ca.uottawa.seg3102.carhms.infrastructure.config

import ca.uottawa.seg3102.carhms.application.usecases.*
import ca.uottawa.seg3102.carhms.application.usecases.implementation.*
import ca.uottawa.seg3102.carhms.application.services.*
import ca.uottawa.seg3102.carhms.domain.common.*
import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.identity.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.notifications.*
import ca.uottawa.seg3102.carhms.domain.registrations.*
import ca.uottawa.seg3102.carhms.domain.reporting.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class DomainWiring {
    @Bean fun identityFacade(directory: IdentityDirectory) = IdentityFacade(directory)
    @Bean fun memberFacade(repo: MemberRepository, factory: MemberFactory, codes: InvitationCodes, id: IdentityFacade, events: DomainEventPublisher, clock: TimeProvider) = MemberFacade(repo,factory,codes,id,events,clock)
    @Bean fun trailFacade(repo: TrailRepository) = TrailFacade(repo)
    @Bean fun hikeFacade(repo: HikeRepository,factory: HikeFactory,trails: TrailFacade,members: MemberFacade,identity: IdentityFacade,events: DomainEventPublisher,clock: TimeProvider) = HikeFacade(repo,factory,trails,members,identity,events,clock)
    @Bean fun registrationFacade(repo: RegistrationRepository,factory: RegistrationFactory,hikes: HikeFacade,members: MemberFacade,trails: TrailFacade,identity: IdentityFacade,events: DomainEventPublisher,clock: TimeProvider) = RegistrationFacade(repo,factory,hikes,members,trails,identity,events,clock)
    @Bean fun notificationFacade(events: DomainEventPublisher,clock: TimeProvider) = NotificationFacade(events,clock)
    @Bean fun reportingFacade(hikes: HikeRepository,registrations: RegistrationRepository) = ReportingFacade(hikes,registrations)

    @Bean fun browseHikes(hikes: HikeFacade,trails: TrailFacade,registrations: RegistrationFacade,members: MemberFacade): BrowseHikes = BrowseHikesImpl(hikes,trails,registrations,members)
    @Bean fun registerHiker(members: MemberFacade,credentials: CredentialService): RegisterHiker = RegisterHikerImpl(members,credentials)
    @Bean fun signUpForHike(registrations: RegistrationFacade,members: MemberFacade,email: EmailService,notifications: NotificationFacade): SignUpForHike = SignUpForHikeImpl(registrations,members,email,notifications)
    @Bean fun cancelSignUp(registrations: RegistrationFacade,members: MemberFacade,email: EmailService,notifications: NotificationFacade): CancelSignUp = CancelSignUpImpl(registrations,members,email,notifications)
    @Bean fun updateHiker(members: MemberFacade): UpdateHiker = UpdateHikerImpl(members)
    @Bean fun closeHike(hikes: HikeFacade): CloseHike = CloseHikeImpl(hikes)
    @Bean fun sendHikeReminder(hikes: HikeFacade,registrations: RegistrationFacade,members: MemberFacade,trails: TrailFacade,weather: WeatherService,email: EmailService,notifications: NotificationFacade,clock: TimeProvider): SendHikeReminder = SendHikeReminderImpl(hikes,registrations,members,trails,weather,email,notifications,clock)
    @Bean fun createHike(hikes: HikeFacade): CreateHike = CreateHikeImpl(hikes)
    @Bean fun cancelHike(hikes: HikeFacade,registrations: RegistrationFacade,members: MemberFacade,email: EmailService,notifications: NotificationFacade): CancelHike = CancelHikeImpl(hikes,registrations,members,email,notifications)
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/infrastructure/external/ExternalAdapters.kt`

```kotlin
package ca.uottawa.seg3102.carhms.infrastructure.external

import ca.uottawa.seg3102.carhms.application.services.*
import ca.uottawa.seg3102.carhms.domain.notifications.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.OffsetDateTime
import java.util.UUID

@Component
class BcryptCredentials(private val db: JdbcTemplate, private val encoder: PasswordEncoder) : CredentialService {
    override fun register(memberId: UUID, rawPassword: String) {
        require(rawPassword.length >= 8) { "Mot de passe trop court" }
        db.update("INSERT INTO user_credentials(member_id,password_hash) VALUES (?,?)",memberId,encoder.encode(rawPassword))
    }
}

@Component
class PostgresEmailOutbox(private val db: JdbcTemplate) : EmailService {
    override fun enqueue(message: EmailMessage) {
        db.update("INSERT INTO notification_outbox(recipient,subject,body) VALUES (?,?,?)",message.recipient,message.subject,message.body)
    }
}

@Component
class MailDispatcher(private val db: JdbcTemplate,private val sender: JavaMailSender) {
    private val log = LoggerFactory.getLogger(javaClass)
    @Scheduled(fixedDelay = 12000, initialDelay = 8000)
    fun dispatch() {
        val queued = db.query("SELECT id,recipient,subject,body FROM notification_outbox WHERE sent_at IS NULL AND attempts<10 ORDER BY id LIMIT 25",
            {rs,_ -> listOf(rs.getString("id"),rs.getString("recipient"),rs.getString("subject"),rs.getString("body"))})
        queued.forEach { row ->
            try {
                val email = SimpleMailMessage().apply { setFrom("no-reply@cairn.local"); setTo(row[1]); subject=row[2]; text=row[3] }
                sender.send(email)
                db.update("UPDATE notification_outbox SET sent_at=now(),attempts=attempts+1,last_error=NULL WHERE id=?",row[0].toLong())
            } catch (e: Exception) {
                log.warn("Courriel en attente : {}",e.message)
                db.update("UPDATE notification_outbox SET attempts=attempts+1,last_error=? WHERE id=?",e.message?.take(400),row[0].toLong())
            }
        }
    }
}

@Component
class OpenMeteoWeather(private val trails: TrailRepository,
                       private val mapper: ObjectMapper,
                       @Value("\${carhms.weather-url}") private val baseUrl: String) : WeatherService {
    @Volatile var demoOutage: Boolean = false
    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()
    override fun forecast(trailId: String): Forecast? {
        if (demoOutage) return null
        val trail = trails.findById(trailId) ?: return null
        val lat = trail.lat ?: return null
        val lon = trail.lon ?: return null
        return try {
            val query = "$baseUrl?latitude=$lat&longitude=$lon&daily=precipitation_sum,snowfall_sum&forecast_days=3&timezone=America%2FToronto"
            val request = HttpRequest.newBuilder(URI.create(query)).timeout(Duration.ofSeconds(5)).GET().build()
            val response = client.send(request,HttpResponse.BodyHandlers.ofString())
            if (response.statusCode()!=200) return null
            val daily = mapper.readTree(response.body()).path("daily")
            Forecast(daily.path("precipitation_sum").path(1).asDouble() > 0.1,
                     daily.path("snowfall_sum").path(1).asDouble() > 0.1)
        } catch (_:Exception) { null }
    }
}

/** Importation d'une copie locale de SEGMENTS officiels de la CCN (source ArcGIS REST).
 * L'absence de connexion conserve les dernières données locales, sans faux résultats. */
@Service
class NccCatalogSync(
    private val mapper: ObjectMapper,
    private val repo: JdbcTrailRepository,
    @Value("\${carhms.ncc-url}") private val baseUrl: String
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build()
    fun sync(limit: Int = 400): Int {
        var saved=0
        var offset=0
        while (offset < limit) {
            val pageSize = minOf(100,limit-offset)
            val params = linkedMapOf("where" to "HIKING='Y' AND TRAIL_NAME IS NOT NULL",
                "outFields" to "OBJECTID,TRAIL_NAME,TRAIL_NAME_FR,DIFFICULTY,SEASON,HIKING",
                "returnGeometry" to "true", "outSR" to "4326", "resultOffset" to "$offset",
                "resultRecordCount" to "$pageSize", "f" to "geojson")
            val uri = "$baseUrl?"+params.entries.joinToString("&") {
                "${URLEncoder.encode(it.key,"UTF-8")}=${URLEncoder.encode(it.value,"UTF-8")}" }
            val json = try {
                val req=HttpRequest.newBuilder(URI.create(uri)).timeout(Duration.ofSeconds(8)).GET().build()
                val response=client.send(req,HttpResponse.BodyHandlers.ofString())
                if (response.statusCode()!=200) throw IllegalStateException("CCN HTTP ${response.statusCode()}")
                mapper.readTree(response.body())
            } catch (e:Exception) {
                log.warn("CCN indisponible : conservation du catalogue local. {}",e.message)
                break
            }
            val features=json.path("features")
            if (!features.isArray || features.size()==0) break
            features.forEach { feature ->
                try {
                    val props=feature.path("properties")
                    if (props.path("HIKING").asText()!="Y") return@forEach
                    val rawDifficulty=props.path("DIFFICULTY").asText("")
                    val difficulty = when {
                        rawDifficulty.contains("Most Difficult",true) -> TrailDifficulty.VERY_DIFFICULT
                        rawDifficulty.contains("Difficult",true) -> TrailDifficulty.DIFFICULT
                        rawDifficulty.contains("Moderate",true) -> TrailDifficulty.MODERATE
                        rawDifficulty.contains("Easy",true) -> TrailDifficulty.EASY
                        else -> return@forEach // pas de classification inventée
                    }
                    val maintenance=props.path("SEASON").asText("")
                    val season=when {
                        maintenance.contains("Year-Round",true) -> TrailSeason.YEAR_ROUND
                        maintenance.contains("Summer",true) -> TrailSeason.SUMMER
                        maintenance.contains("Winter",true) -> TrailSeason.WINTER
                        else -> return@forEach // saison inconnue : ne pas autoriser la planification
                    }
                    val nameFr=props.path("TRAIL_NAME_FR").asText("")
                    val nameEn=props.path("TRAIL_NAME").asText("")
                    val name=if (nameFr.isNotBlank() && nameFr!="N/A") nameFr else nameEn
                    if (name.isBlank()||name=="N/A") return@forEach
                    val geometry=feature.path("geometry")
                    val coords=geometry.path("coordinates")
                    val first=when (geometry.path("type").asText()) {
                        "MultiLineString" -> coords.path(0).path(0)
                        "LineString" -> coords.path(0)
                        else -> return@forEach
                    }
                    if (!first.isArray || first.size()<2) return@forEach
                    val lon=first.path(0).asDouble(); val lat=first.path(1).asDouble()
                    if (lat !in 44.5..46.5 || lon !in -77.0..-74.0) return@forEach
                    val id="NCC-"+props.path("OBJECTID").asText()
                    repo.save(Trail(id,name,difficulty,true,season,"Début du segment CCN ($lat, $lon)",lat,lon,mapper.writeValueAsString(geometry)))
                    saved++
                } catch (e:Exception) { log.debug("Segment ignoré : {}",e.message) }
            }
            offset += features.size()
            if (features.size()<pageSize) break
        }
        log.info("Segments CCN importés ou actualisés : {}",saved)
        return saved
    }
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/infrastructure/persistence/JdbcAdapters.kt`

```kotlin
package ca.uottawa.seg3102.carhms.infrastructure.persistence

import ca.uottawa.seg3102.carhms.domain.common.*
import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.identity.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.registrations.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.stereotype.Repository
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.sql.ResultSet
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

private fun ResultSet.oid(key: String): UUID = getObject(key, UUID::class.java)
private fun ResultSet.date(key: String): LocalDate = getDate(key).toLocalDate()
private fun ResultSet.odt(key: String): OffsetDateTime = getObject(key, OffsetDateTime::class.java)

@Repository
class JdbcMemberRepository(private val db: JdbcTemplate) : MemberRepository {
    private fun map(rs: ResultSet) = Member(
        rs.oid("id"), rs.getString("email"), rs.getString("full_name"),
        rs.getString("telephone"), rs.getString("address"), rs.date("birth_date"),
        rs.getString("emergency_name"), rs.getString("emergency_phone"),
        SkillLevel.valueOf(rs.getString("skill_level")), MembershipStatus.valueOf(rs.getString("membership")),
        rs.getString("certificate_number")?.let {
            OrganizerCertificate(it, rs.date("certificate_issued"), rs.date("certificate_expires"), TrailDifficulty.valueOf(rs.getString("certificate_difficulty")))
        }
    )
    override fun byId(id: UUID): Member? = db.query("SELECT * FROM members WHERE id=?", {rs,_ -> map(rs)}, id).firstOrNull()
    override fun byEmail(email: String): Member? = db.query("SELECT * FROM members WHERE lower(email)=lower(?)", {rs,_ -> map(rs)}, email).firstOrNull()
    override fun save(member: Member) {
        db.update("""INSERT INTO members(id,email,full_name,telephone,address,birth_date,emergency_name,emergency_phone,skill_level,membership,certificate_number,certificate_issued,certificate_expires,certificate_difficulty)
          VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET
          full_name=excluded.full_name,telephone=excluded.telephone,address=excluded.address,
          emergency_name=excluded.emergency_name,emergency_phone=excluded.emergency_phone,
          skill_level=excluded.skill_level,membership=excluded.membership,
          certificate_number=excluded.certificate_number,certificate_issued=excluded.certificate_issued,
          certificate_expires=excluded.certificate_expires,certificate_difficulty=excluded.certificate_difficulty""".trimIndent(),
            member.id, member.email.lowercase(), member.fullName, member.telephone, member.address, member.birthDate,
            member.emergencyName, member.emergencyPhone, member.skillLevel.name, member.membership.name,
            member.certificate?.number, member.certificate?.issuedAt, member.certificate?.expiresAt,
            member.certificate?.maximumDifficulty?.name)
    }
}

@Component
class UuidMemberFactory : MemberFactory {
    override fun create(data: NewMember) = Member(UUID.randomUUID(), data.email.lowercase(), data.fullName, data.telephone, data.address, data.birthDate, data.emergencyName, data.emergencyPhone, data.skill)
}

@Repository
class JdbcInvitationCodes(private val db: JdbcTemplate) : InvitationCodes {
    override fun consume(code: String): Boolean = db.update("UPDATE invitation_codes SET used_at=now() WHERE code=? AND used_at IS NULL", code) == 1
}

@Repository
class JdbcIdentityDirectory(private val db: JdbcTemplate) : IdentityDirectory {
    override fun findActor(id: UUID): UserPermissions? {
        val exists = db.queryForObject("SELECT EXISTS(SELECT 1 FROM members WHERE id=?)", Boolean::class.java, id) ?: false
        if (!exists) return null
        val roles = db.query("SELECT role FROM member_roles WHERE member_id=?", {rs,_ -> Role.valueOf(rs.getString(1))}, id).toSet()
        return UserPermissions(id, roles)
    }
    override fun grant(id: UUID, role: Role) {
        db.update("INSERT INTO member_roles(member_id,role) VALUES (?,?) ON CONFLICT DO NOTHING", id, role.name)
    }
}

@Repository
class JdbcHikeRepository(private val db: JdbcTemplate) : HikeRepository {
    private fun map(rs: ResultSet) = Hike(
        rs.oid("id"), rs.oid("organizer_id"), rs.getString("title"), rs.getString("description"),
        rs.getString("trail_id"), rs.odt("starts_at"), rs.getInt("duration_minutes"),
        rs.odt("deadline"), rs.getInt("capacity"), HikeStatus.valueOf(rs.getString("status")),
        rs.getString("cancellation_reason"), rs.getObject("meeting_lat") as Double?, rs.getObject("meeting_lon") as Double?
    )
    override fun byId(id: UUID): Hike? {
        val lock = if (TransactionSynchronizationManager.isActualTransactionActive()) " FOR UPDATE" else ""
        return db.query("SELECT * FROM hikes WHERE id=?$lock", {rs,_ -> map(rs)}, id).firstOrNull()
    }
    override fun all(): List<Hike> = db.query("SELECT * FROM hikes ORDER BY starts_at", {rs,_ -> map(rs)})
    override fun save(hike: Hike) {
        db.update("""INSERT INTO hikes(id,organizer_id,title,description,trail_id,starts_at,duration_minutes,deadline,capacity,status,cancellation_reason,meeting_lat,meeting_lon)
           VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET
           status=excluded.status,cancellation_reason=excluded.cancellation_reason,
           title=excluded.title,description=excluded.description,meeting_lat=excluded.meeting_lat,meeting_lon=excluded.meeting_lon""".trimIndent(),
            hike.id, hike.organizerId, hike.title, hike.description, hike.trailId, hike.startAt,
            hike.durationMinutes, hike.deadline, hike.capacity, hike.status.name, hike.cancellationReason,
            hike.meetingLat, hike.meetingLon)
    }
}

@Component
class UuidHikeFactory : HikeFactory {
    override fun create(data: NewHike) = Hike(UUID.randomUUID(), data.organizerId, data.title, data.description,
        data.trailId, data.startAt, data.durationMinutes, data.deadline, data.capacity,
        meetingLat = data.meetingLat, meetingLon = data.meetingLon)
}

@Repository
class JdbcRegistrationRepository(private val db: JdbcTemplate) : RegistrationRepository {
    private fun map(rs: ResultSet) = Registration(rs.oid("id"), rs.oid("hiker_id"), rs.oid("hike_id"), rs.odt("registered_at"), RegistrationStatus.valueOf(rs.getString("status")))
    override fun byId(id: UUID): Registration? = db.query("SELECT * FROM registrations WHERE id=?", {rs,_ -> map(rs)}, id).firstOrNull()
    override fun forHike(hikeId: UUID): List<Registration> = db.query("SELECT * FROM registrations WHERE hike_id=? ORDER BY registered_at,id", {rs,_ -> map(rs)}, hikeId)
    override fun save(registration: Registration) {
        db.update("""INSERT INTO registrations(id,hiker_id,hike_id,registered_at,status) VALUES (?,?,?,?,?)
           ON CONFLICT(id) DO UPDATE SET status=excluded.status""".trimIndent(),
            registration.id, registration.hikerId, registration.hikeId, registration.registeredAt, registration.status.name)
    }
}

@Component
class UuidRegistrationFactory : RegistrationFactory {
    override fun create(hikerId: UUID, hikeId: UUID, at: OffsetDateTime, status: RegistrationStatus) =
        Registration(UUID.randomUUID(), hikerId, hikeId, at, status)
}

@Repository
class JdbcTrailRepository(private val db: JdbcTemplate) : TrailRepository {
    private fun map(rs: ResultSet) = Trail(rs.getString("id"), rs.getString("name"), TrailDifficulty.valueOf(rs.getString("difficulty")),
        rs.getBoolean("hiking_allowed"), TrailSeason.valueOf(rs.getString("season")), rs.getString("meeting_point"),
        rs.getObject("lat") as Double?, rs.getObject("lon") as Double?, rs.getString("geojson"))
    override fun findById(id: String): Trail? = db.query("SELECT * FROM trails WHERE id=?", {rs,_ -> map(rs)}, id).firstOrNull()
    override fun findAll(): List<Trail> = db.query("SELECT * FROM trails ORDER BY name LIMIT 500", {rs,_ -> map(rs)})
    fun save(trail: Trail, source: String = "NCC") {
        db.update("""INSERT INTO trails(id,name,difficulty,hiking_allowed,season,meeting_point,lat,lon,geojson,source,synced_at)
          VALUES (?,?,?,?,?,?,?,?,?,?,now()) ON CONFLICT(id) DO UPDATE SET
          name=excluded.name,difficulty=excluded.difficulty,hiking_allowed=excluded.hiking_allowed,
          season=excluded.season,meeting_point=excluded.meeting_point,lat=excluded.lat,lon=excluded.lon,
          geojson=excluded.geojson,synced_at=now()""".trimIndent(), trail.id, trail.name,
            trail.difficulty.name, trail.hikingAllowed, trail.season.name, trail.meetingPoint, trail.lat, trail.lon, trail.geojson, source)
    }
}

@Component
class JdbcDomainEventPublisher(private val db: JdbcTemplate, private val mapper: ObjectMapper) : DomainEventPublisher {
    override fun publish(event: DomainEvent) {
        db.update("INSERT INTO event_log(aggregate_id,event_type,actor_id,occurred_at,payload) VALUES (?,?,?,?,?)",
            event.aggregateId, event.javaClass.simpleName, event.actorId, event.occurredAt, mapper.writeValueAsString(event))
    }
}

@Component
class SystemTimeProvider : TimeProvider {
    override fun now(): OffsetDateTime = OffsetDateTime.now(java.time.ZoneId.of("America/Toronto"))
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/infrastructure/persistence/JdbcAdministration.kt`

```kotlin
package ca.uottawa.seg3102.carhms.infrastructure.persistence

import ca.uottawa.seg3102.carhms.application.services.AdministrationPort
import ca.uottawa.seg3102.carhms.application.services.OutboxStatus
import ca.uottawa.seg3102.carhms.infrastructure.external.NccCatalogSync
import ca.uottawa.seg3102.carhms.infrastructure.external.OpenMeteoWeather
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class JdbcAdministration(private val db:JdbcTemplate,private val ncc:NccCatalogSync,
    private val weather:OpenMeteoWeather):AdministrationPort {
    override fun memberIds() = db.query("SELECT id FROM members ORDER BY full_name", {rs,_ -> rs.getObject(1,UUID::class.java)})
    override fun createInvitation(code:String) { db.update("INSERT INTO invitation_codes(code) VALUES (?)",code) }
    override fun outbox():List<OutboxStatus> = db.query("""SELECT id,recipient,subject,sent_at,attempts,last_error
      FROM notification_outbox ORDER BY id DESC LIMIT 70""".trimIndent(), {rs,_ ->
        OutboxStatus(rs.getLong("id"),rs.getString("recipient"),rs.getString("subject"),rs.getInt("attempts"),
            rs.getString("sent_at"),rs.getString("last_error"))
    })
    override fun syncTrails():Int = ncc.sync()
    override fun simulateWeatherOutage(enabled:Boolean) { weather.demoOutage=enabled }
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/infrastructure/scheduled/BackgroundJobs.kt`

```kotlin
package ca.uottawa.seg3102.carhms.infrastructure.scheduled

import ca.uottawa.seg3102.carhms.application.queries.HikeScheduling
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class BackgroundJobs(private val jobs:HikeScheduling,private val db:JdbcTemplate) {
    private val log=LoggerFactory.getLogger(javaClass)
    @Scheduled(cron="0 * * * * *",zone="America/Toronto")
    fun closeHikes() { try { jobs.closeEligible() } catch(e:Exception) { log.warn("Fermeture planifiée : {}",e.message) } }

    @Scheduled(cron="0 0 7 * * *",zone="America/Toronto")
    fun dailyReminders() {
        jobs.upcomingTomorrow().forEach { id ->
            try {
                if(db.update("INSERT INTO reminder_runs(hike_id) VALUES (?) ON CONFLICT DO NOTHING",id)==1) {
                    try { jobs.sendOne(id) }
                    catch(e:Exception) {
                        db.update("DELETE FROM reminder_runs WHERE hike_id=?",id)
                        throw e
                    }
                }
            } catch(e:Exception) { log.warn("Rappel planifié {} : {}",id,e.message) }
        }
    }
}

```

## `src/main/kotlin/ca/uottawa/seg3102/carhms/infrastructure/web/ApiControllers.kt`

```kotlin
package ca.uottawa.seg3102.carhms.infrastructure.web

import ca.uottawa.seg3102.carhms.application.dtos.queries.*
import ca.uottawa.seg3102.carhms.application.queries.ApplicationQueries
import ca.uottawa.seg3102.carhms.application.queries.HikeScheduling
import ca.uottawa.seg3102.carhms.application.usecases.*
import ca.uottawa.seg3102.carhms.domain.members.MembershipStatus
import ca.uottawa.seg3102.carhms.domain.members.SkillLevel
import ca.uottawa.seg3102.carhms.domain.trails.TrailDifficulty
import ca.uottawa.seg3102.carhms.infrastructure.auth.CurrentActor
import ca.uottawa.seg3102.carhms.infrastructure.external.NccCatalogSync
import ca.uottawa.seg3102.carhms.infrastructure.external.OpenMeteoWeather
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import org.springframework.dao.DataIntegrityViolationException
import java.time.LocalDate
import java.util.UUID

@RestController
@RequestMapping("/api")
class PublicAndMemberController(
    private val queries: ApplicationQueries, private val actor: CurrentActor,
    private val register: RegisterHiker,private val signup: SignUpForHike,
    private val cancelSignup: CancelSignUp,private val update: UpdateHiker,
    private val create: CreateHike,private val cancelHike: CancelHike
) {
    @GetMapping("/trails") fun trails() = queries.trailList()
    @GetMapping("/hikes") fun hikes() = queries.browse(null)
    @GetMapping("/hikes/{id}") fun hike(@PathVariable id:UUID) = queries.one(id,null)
    @PostMapping("/hikers/register") fun register(@RequestBody data:RegisterHikerQuery) = mapOf("id" to register.register(data))
    @GetMapping("/hikers/me") fun myProfile() = queries.profile(actor.id())
    @PutMapping("/hikers/me") fun editProfile(@RequestBody body:UpdateOwnProfile) {
        val id=actor.id()
        update.updateProfile(UpdateHikerProfileQuery(id,id,body.fullName,body.telephone,body.address,
            body.emergencyContactName,body.emergencyContactPhone,body.skillLevel))
    }
    @PostMapping("/hikes/{id}/signups") fun signUp(@PathVariable id:UUID) = signup.signUp(SignUpForHikeQuery(actor.id(),id))
    @GetMapping("/my/registrations") fun myRegistrations() = queries.ownRegistrations(actor.id())
    @DeleteMapping("/my/registrations/{id}") fun cancelRegistration(@PathVariable id:UUID) = cancelSignup.cancel(CancelSignUpQuery(actor.id(),id))
    @PreAuthorize("hasAnyAuthority('ORGANIZER','ADMINISTRATOR')")
    @GetMapping("/my/hikes") fun myHikes() = queries.ownHikes(actor.id())
    @PreAuthorize("hasAnyAuthority('ORGANIZER','ADMINISTRATOR')")
    @PostMapping("/hikes") fun createHike(@RequestBody body:CreateHikeRequest): Map<String,UUID> =
        mapOf("id" to create.create(CreateHikeQuery(actor.id(),body.title,body.description,body.trailId,body.startAt,
            body.durationMinutes,body.deadline,body.capacity,body.meetingLat,body.meetingLon)))
    @PreAuthorize("hasAnyAuthority('ORGANIZER','ADMINISTRATOR')")
    @PostMapping("/hikes/{id}/cancel") fun cancelHike(@PathVariable id:UUID,@RequestBody request:CancelHikeRequest) =
        cancelHike.cancel(CancelHikeQuery(id,actor.id(),request.reason))
}

data class UpdateOwnProfile(val fullName:String,val telephone:String,val address:String,
    val emergencyContactName:String,val emergencyContactPhone:String,val skillLevel:SkillLevel)
data class CreateHikeRequest(val title:String,val description:String,val trailId:String,
    val startAt:java.time.OffsetDateTime,val durationMinutes:Int,
    val deadline:java.time.OffsetDateTime,val capacity:Int,
    val meetingLat:Double?=null,val meetingLon:Double?=null)
data class CancelHikeRequest(val reason:String)
data class MembershipChange(val status:MembershipStatus)
data class OrganizerApproval(val certificateNumber:String,val issueDate:LocalDate,
    val expirationDate:LocalDate,val maximumDifficulty:TrailDifficulty)
data class InvitationRequest(val code:String)

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasAuthority('ADMINISTRATOR')")
class AdminController(private val admin:ca.uottawa.seg3102.carhms.application.services.AdministrationService,
    private val actor:CurrentActor) {
    @GetMapping("/members") fun members() = admin.members()
    @PutMapping("/members/{id}/membership") fun membership(@PathVariable id:UUID,@RequestBody req:MembershipChange) =
        admin.membership(actor.id(),id,req.status)
    @PostMapping("/members/{id}/organizer") fun approve(@PathVariable id:UUID,@RequestBody req:OrganizerApproval) =
        admin.approve(actor.id(),id,req.certificateNumber,req.issueDate,req.expirationDate,req.maximumDifficulty)
    @PostMapping("/invitations") fun invitation(@RequestBody req:InvitationRequest):Map<String,String> =
        mapOf("code" to admin.invite(req.code))
    @GetMapping("/hikes") fun allHikes() = admin.hikes(actor.id())
    @GetMapping("/report") fun report(@RequestParam trailId:String,@RequestParam from:LocalDate,@RequestParam to:LocalDate) = admin.report(trailId,from,to)
    @PostMapping("/jobs/close") fun close() = mapOf("fermees" to admin.close())
    @PostMapping("/jobs/remind") fun remind():Map<String,Any> = mapOf("randonnées" to admin.reminders())
    @PostMapping("/trails/sync") fun syncTrails() = mapOf("segmentsImportes" to admin.sync())
    @PostMapping("/weather/outage") fun weatherOutage(@RequestParam enabled:Boolean):Map<String,Boolean> {
        admin.weatherOutage(enabled); return mapOf("simulationIndisponibilite" to enabled)
    }
    @GetMapping("/outbox") fun outbox() = admin.outbox()
}

@RestControllerAdvice
class ApiErrors {
    @ExceptionHandler(IllegalArgumentException::class,IllegalStateException::class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    fun invalid(e:Exception) = mapOf("erreur" to (e.message?:"Données invalides"))
    @ExceptionHandler(DataIntegrityViolationException::class)
    @ResponseStatus(HttpStatus.CONFLICT)
    fun conflict(e:Exception) = mapOf("erreur" to "Opération conflictuelle ou déjà effectuée")
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException::class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    fun forbidden(e:Exception) = mapOf("erreur" to "Accès non autorisé")
}

```

## `src/main/resources/application.yml`

```yaml
spring:
  datasource:
    url: ${DB_URL:jdbc:postgresql://localhost:5432/carhms}
    username: ${DB_USER:carhms}
    password: ${DB_PASSWORD:carhms_local_only}
  flyway:
    enabled: true
  mail:
    host: ${SMTP_HOST:localhost}
    port: ${SMTP_PORT:1025}
    properties:
      mail.smtp.connectiontimeout: 3000
      mail.smtp.timeout: 3000
server:
  port: 8080
  servlet:
    session:
      cookie:
        http-only: true
        same-site: lax
        secure: ${COOKIE_SECURE:false}
      timeout: 2h
carhms:
  weather-url: ${WEATHER_URL:https://api.open-meteo.com/v1/forecast}
  ncc-url: ${NCC_URL:https://services2.arcgis.com/WLyMuW006nKOfa5Z/arcgis/rest/services/NCC_Paths_and_Trails/FeatureServer/1/query}
  catalog-sync-on-start: ${NCC_SYNC_START:true}
  demo-seed: ${DEMO_SEED:true}
  demo-password: ${DEMO_PASSWORD:Demo2026!ChangeMe}
  seed-code: ${SEED_CODE:CAIRN-INVITATION-2026}
logging:
  level:
    root: INFO

```

## `src/main/resources/db/migration/V1__schema.sql`

```sql
CREATE TABLE IF NOT EXISTS members (
 id UUID PRIMARY KEY, email VARCHAR(320) NOT NULL UNIQUE, full_name TEXT NOT NULL,
 telephone TEXT NOT NULL, address TEXT NOT NULL, birth_date DATE NOT NULL,
 emergency_name TEXT NOT NULL, emergency_phone TEXT NOT NULL,
 skill_level VARCHAR(30) NOT NULL, membership VARCHAR(30) NOT NULL,
 certificate_number TEXT, certificate_issued DATE, certificate_expires DATE,
 certificate_difficulty VARCHAR(30)
);
CREATE TABLE IF NOT EXISTS user_credentials (
 member_id UUID PRIMARY KEY REFERENCES members(id), password_hash TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS member_roles (
 member_id UUID NOT NULL REFERENCES members(id), role VARCHAR(30) NOT NULL,
 PRIMARY KEY(member_id,role)
);
CREATE TABLE IF NOT EXISTS invitation_codes (
 code VARCHAR(100) PRIMARY KEY, used_at TIMESTAMPTZ
);
CREATE TABLE IF NOT EXISTS trails (
 id VARCHAR(100) PRIMARY KEY, name TEXT NOT NULL, difficulty VARCHAR(30) NOT NULL,
 hiking_allowed BOOLEAN NOT NULL, season VARCHAR(30) NOT NULL,
 meeting_point TEXT NOT NULL, lat DOUBLE PRECISION, lon DOUBLE PRECISION,
 geojson TEXT, source VARCHAR(40) NOT NULL DEFAULT 'NCC', synced_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS hikes (
 id UUID PRIMARY KEY, organizer_id UUID NOT NULL REFERENCES members(id),
 title TEXT NOT NULL, description TEXT NOT NULL,
 trail_id VARCHAR(100) NOT NULL REFERENCES trails(id),
 starts_at TIMESTAMPTZ NOT NULL, duration_minutes INTEGER NOT NULL,
 deadline TIMESTAMPTZ NOT NULL, capacity INTEGER NOT NULL,
 status VARCHAR(30) NOT NULL, cancellation_reason TEXT,
 meeting_lat DOUBLE PRECISION, meeting_lon DOUBLE PRECISION
);
CREATE INDEX IF NOT EXISTS ix_hikes_start ON hikes(starts_at);
CREATE TABLE IF NOT EXISTS registrations (
 id UUID PRIMARY KEY, hiker_id UUID NOT NULL REFERENCES members(id),
 hike_id UUID NOT NULL REFERENCES hikes(id), registered_at TIMESTAMPTZ NOT NULL,
 status VARCHAR(30) NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_active_registration ON registrations(hiker_id,hike_id) WHERE status <> 'CANCELLED';
CREATE INDEX IF NOT EXISTS ix_registrations_hike ON registrations(hike_id,registered_at);
CREATE TABLE IF NOT EXISTS event_log (
 id BIGSERIAL PRIMARY KEY, aggregate_id UUID NOT NULL, event_type TEXT NOT NULL,
 actor_id TEXT NOT NULL, occurred_at TIMESTAMPTZ NOT NULL, payload TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS notification_outbox (
 id BIGSERIAL PRIMARY KEY, recipient TEXT NOT NULL, subject TEXT NOT NULL,
 body TEXT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 sent_at TIMESTAMPTZ, attempts INTEGER NOT NULL DEFAULT 0, last_error TEXT
);
CREATE TABLE IF NOT EXISTS reminder_runs (
 hike_id UUID PRIMARY KEY REFERENCES hikes(id), sent_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

```

## `src/test/kotlin/ca/uottawa/seg3102/carhms/contracts/RunContractsTest.kt`

```kotlin
package ca.uottawa.seg3102.carhms.contracts

import org.junit.platform.suite.api.ConfigurationParameter
import org.junit.platform.suite.api.IncludeEngines
import org.junit.platform.suite.api.SelectClasspathResource
import org.junit.platform.suite.api.Suite
import io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME

@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("contracts")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "ca.uottawa.seg3102.carhms.contracts")
class RunContractsTest

```

## `src/test/kotlin/ca/uottawa/seg3102/carhms/contracts/StepBindings.kt`

```kotlin
package ca.uottawa.seg3102.carhms.contracts

import io.cucumber.java.en.Given

/** Correspondances exactes des étapes; générées depuis les 11 contrats. */
class StepBindings {
    private val handler = Steps()

    @Given("^\\Qaucun compte de randonneur n'est créé\\E${'$'}")
    fun etape001() = handler.step("aucun compte de randonneur n'est créé")

    @Given("^\\Qaucun inscrit uniquement en attente ne reçoit ce rappel\\E${'$'}")
    fun etape002() = handler.step("aucun inscrit uniquement en attente ne reçoit ce rappel")

    @Given("^\\Qaucune deuxième inscription active n'est créée\\E${'$'}")
    fun etape003() = handler.step("aucune deuxième inscription active n'est créée")

    @Given("^\\Qaucune nouvelle inscription ni annulation n'est acceptée\\E${'$'}")
    fun etape004() = handler.step("aucune nouvelle inscription ni annulation n'est acceptée")

    @Given("^\\Qaucune randonnée n'est créée\\E${'$'}")
    fun etape005() = handler.step("aucune randonnée n'est créée")

    @Given("^\\Qchaque inscrit confirmé reçoit un rappel avec les détails de la randonnée\\E${'$'}")
    fun etape006() = handler.step("chaque inscrit confirmé reçoit un rappel avec les détails de la randonnée")

    @Given("^\\Qdes randonnées ouvertes et une randonnée annulée\\E${'$'}")
    fun etape007() = handler.step("des randonnées ouvertes et une randonnée annulée")

    @Given("^\\Qdes randonnées sur plusieurs sentiers et à diverses dates\\E${'$'}")
    fun etape008() = handler.step("des randonnées sur plusieurs sentiers et à diverses dates")

    @Given("^\\Qil demande de modifier le profil d'un autre randonneur\\E${'$'}")
    fun etape009() = handler.step("il demande de modifier le profil d'un autre randonneur")

    @Given("^\\Qil indique une expiration antérieure à la délivrance\\E${'$'}")
    fun etape010() = handler.step("il indique une expiration antérieure à la délivrance")

    @Given("^\\Qil rejoint la fin de la liste d'attente horodatée\\E${'$'}")
    fun etape011() = handler.step("il rejoint la fin de la liste d'attente horodatée")

    @Given("^\\Qil soumet un numéro de téléphone et une adresse valides\\E${'$'}")
    fun etape012() = handler.step("il soumet un numéro de téléphone et une adresse valides")

    @Given("^\\Qil tente de créer la randonnée\\E${'$'}")
    fun etape013() = handler.step("il tente de créer la randonnée")

    @Given("^\\Qil tente de modifier un statut d'adhésion\\E${'$'}")
    fun etape014() = handler.step("il tente de modifier un statut d'adhésion")

    @Given("^\\Qil tente de s'y inscrire une deuxième fois\\E${'$'}")
    fun etape015() = handler.step("il tente de s'y inscrire une deuxième fois")

    @Given("^\\Ql'administrateur annule la randonnée avec un motif non vide\\E${'$'}")
    fun etape016() = handler.step("l'administrateur annule la randonnée avec un motif non vide")

    @Given("^\\Ql'administrateur fournit un certificat numéroté, des dates valides et un niveau maximal\\E${'$'}")
    fun etape017() = handler.step("l'administrateur fournit un certificat numéroté, des dates valides et un niveau maximal")

    @Given("^\\Ql'administrateur place son adhésion au statut « SUSPENDUE »\\E${'$'}")
    fun etape018() = handler.step("l'administrateur place son adhésion au statut « SUSPENDUE »")

    @Given("^\\Ql'annulation est refusée\\E${'$'}")
    fun etape019() = handler.step("l'annulation est refusée")

    @Given("^\\Ql'annulation est refusée et l'inscription ne change pas\\E${'$'}")
    fun etape020() = handler.step("l'annulation est refusée et l'inscription ne change pas")

    @Given("^\\Ql'auteur de la transition est enregistré comme « SYSTEM »\\E${'$'}")
    fun etape021() = handler.step("l'auteur de la transition est enregistré comme « SYSTEM »")

    @Given("^\\Ql'identité de l'administrateur est enregistrée\\E${'$'}")
    fun etape022() = handler.step("l'identité de l'administrateur est enregistrée")

    @Given("^\\Ql'inscription du titulaire passe à « ANNULÉE »\\E${'$'}")
    fun etape023() = handler.step("l'inscription du titulaire passe à « ANNULÉE »")

    @Given("^\\Ql'inscription est refusée\\E${'$'}")
    fun etape024() = handler.step("l'inscription est refusée")

    @Given("^\\Ql'opération est refusée\\E${'$'}")
    fun etape025() = handler.step("l'opération est refusée")

    @Given("^\\Ql'organisateur soumet un titre, une description, un horaire, une durée et une capacité valides\\E${'$'}")
    fun etape026() = handler.step("l'organisateur soumet un titre, une description, un horaire, une durée et une capacité valides")

    @Given("^\\Qla certification n'est pas enregistrée\\E${'$'}")
    fun etape027() = handler.step("la certification n'est pas enregistrée")

    @Given("^\\Qla création du compte est refusée\\E${'$'}")
    fun etape028() = handler.step("la création du compte est refusée")

    @Given("^\\Qla création est refusée\\E${'$'}")
    fun etape029() = handler.step("la création est refusée")

    @Given("^\\Qla date limite d'inscription est atteinte\\E${'$'}")
    fun etape030() = handler.step("la date limite d'inscription est atteinte")

    @Given("^\\Qla date limite d'inscription n'est pas atteinte\\E${'$'}")
    fun etape031() = handler.step("la date limite d'inscription n'est pas atteinte")

    @Given("^\\Qla date limite d'inscription se situe dans les 14 jours précédant le départ\\E${'$'}")
    fun etape032() = handler.step("la date limite d'inscription se situe dans les 14 jours précédant le départ")

    @Given("^\\Qla date limite est fixée à 15 jours avant le départ\\E${'$'}")
    fun etape033() = handler.step("la date limite est fixée à 15 jours avant le départ")

    @Given("^\\Qla première inscription en attente passe à « CONFIRMÉE »\\E${'$'}")
    fun etape034() = handler.step("la première inscription en attente passe à « CONFIRMÉE »")

    @Given("^\\Qla randonnée annulée n'est pas présentée\\E${'$'}")
    fun etape035() = handler.step("la randonnée annulée n'est pas présentée")

    @Given("^\\Qla randonnée complète est affichée avec zéro place disponible\\E${'$'}")
    fun etape036() = handler.step("la randonnée complète est affichée avec zéro place disponible")

    @Given("^\\Qla randonnée devient complète\\E${'$'}")
    fun etape037() = handler.step("la randonnée devient complète")

    @Given("^\\Qla randonnée passe au statut « FERMÉE »\\E${'$'}")
    fun etape038() = handler.step("la randonnée passe au statut « FERMÉE »")

    @Given("^\\Qla randonnée redevient ouverte\\E${'$'}")
    fun etape039() = handler.step("la randonnée redevient ouverte")

    @Given("^\\Qla seconde inscription conserve sa place dans la file\\E${'$'}")
    fun etape040() = handler.step("la seconde inscription conserve sa place dans la file")

    @Given("^\\Qle code d'invitation ne peut plus servir à une autre inscription\\E${'$'}")
    fun etape041() = handler.step("le code d'invitation ne peut plus servir à une autre inscription")

    @Given("^\\Qle membre soumet ses données sans consentement du tuteur légal\\E${'$'}")
    fun etape042() = handler.step("le membre soumet ses données sans consentement du tuteur légal")

    @Given("^\\Qle message contient un avertissement météorologique\\E${'$'}")
    fun etape043() = handler.step("le message contient un avertissement météorologique")

    @Given("^\\Qle nom du sentier, l'organisateur et les places disponibles sont indiqués\\E${'$'}")
    fun etape044() = handler.step("le nom du sentier, l'organisateur et les places disponibles sont indiqués")

    @Given("^\\Qle nouveau statut est enregistré\\E${'$'}")
    fun etape045() = handler.step("le nouveau statut est enregistré")

    @Given("^\\Qle randonneur demande son inscription\\E${'$'}")
    fun etape046() = handler.step("le randonneur demande son inscription")

    @Given("^\\Qle randonneur devient organisateur de randonnée\\E${'$'}")
    fun etape047() = handler.step("le randonneur devient organisateur de randonnée")

    @Given("^\\Qle randonneur ne peut plus effectuer de nouvelle inscription\\E${'$'}")
    fun etape048() = handler.step("le randonneur ne peut plus effectuer de nouvelle inscription")

    @Given("^\\Qle randonneur s'inscrit à la randonnée\\E${'$'}")
    fun etape049() = handler.step("le randonneur s'inscrit à la randonnée")

    @Given("^\\Qle randonneur tente de s'inscrire à une randonnée\\E${'$'}")
    fun etape050() = handler.step("le randonneur tente de s'inscrire à une randonnée")

    @Given("^\\Qle rappel est envoyé sans avertissement météorologique\\E${'$'}")
    fun etape051() = handler.step("le rappel est envoyé sans avertissement météorologique")

    @Given("^\\Qle service météorologique annonce de la pluie au point de départ\\E${'$'}")
    fun etape052() = handler.step("le service météorologique annonce de la pluie au point de départ")

    @Given("^\\Qle service météorologique est indisponible\\E${'$'}")
    fun etape053() = handler.step("le service météorologique est indisponible")

    @Given("^\\Qle statut de la randonnée devient « ANNULÉE »\\E${'$'}")
    fun etape054() = handler.step("le statut de la randonnée devient « ANNULÉE »")

    @Given("^\\Qle statut de la randonnée reste « ANNULÉE »\\E${'$'}")
    fun etape055() = handler.step("le statut de la randonnée reste « ANNULÉE »")

    @Given("^\\Qle système demande le nom du tuteur et son acceptation de la décharge\\E${'$'}")
    fun etape056() = handler.step("le système demande le nom du tuteur et son acceptation de la décharge")

    @Given("^\\Qle système exécute la fermeture automatique\\E${'$'}")
    fun etape057() = handler.step("le système exécute la fermeture automatique")

    @Given("^\\Qle système prépare le rappel\\E${'$'}")
    fun etape058() = handler.step("le système prépare le rappel")

    @Given("^\\Qle système prépare les rappels\\E${'$'}")
    fun etape059() = handler.step("le système prépare les rappels")

    @Given("^\\Qle système vérifie les fermetures à effectuer\\E${'$'}")
    fun etape060() = handler.step("le système vérifie les fermetures à effectuer")

    @Given("^\\Qle titulaire de la place confirmée annule son inscription\\E${'$'}")
    fun etape061() = handler.step("le titulaire de la place confirmée annule son inscription")

    @Given("^\\Qles détails de certification sont enregistrés\\E${'$'}")
    fun etape062() = handler.step("les détails de certification sont enregistrés")

    @Given("^\\Qles randonnées ouvertes sont présentées par date croissante\\E${'$'}")
    fun etape063() = handler.step("les randonnées ouvertes sont présentées par date croissante")

    @Given("^\\Qsa position lui est communiquée\\E${'$'}")
    fun etape064() = handler.step("sa position lui est communiquée")

    @Given("^\\Qses informations personnelles sont mises à jour\\E${'$'}")
    fun etape065() = handler.step("ses informations personnelles sont mises à jour")

    @Given("^\\Qseules les randonnées correspondant aux trois filtres sont présentées\\E${'$'}")
    fun etape066() = handler.step("seules les randonnées correspondant aux trois filtres sont présentées")

    @Given("^\\Qson créateur est enregistré\\E${'$'}")
    fun etape067() = handler.step("son créateur est enregistré")

    @Given("^\\Qson inscription est confirmée et horodatée\\E${'$'}")
    fun etape068() = handler.step("son inscription est confirmée et horodatée")

    @Given("^\\Qson organisateur demande son annulation\\E${'$'}")
    fun etape069() = handler.step("son organisateur demande son annulation")

    @Given("^\\Qson statut initial est « OUVERTE »\\E${'$'}")
    fun etape070() = handler.step("son statut initial est « OUVERTE »")

    @Given("^\\Qtoutes les inscriptions confirmées et en attente deviennent « ANNULÉE »\\E${'$'}")
    fun etape071() = handler.step("toutes les inscriptions confirmées et en attente deviennent « ANNULÉE »")

    @Given("^\\Qun administrateur authentifié\\E${'$'}")
    fun etape072() = handler.step("un administrateur authentifié")

    @Given("^\\Qun administrateur authentifié et un randonneur actif\\E${'$'}")
    fun etape073() = handler.step("un administrateur authentifié et un randonneur actif")

    @Given("^\\Qun code d'invitation inconnu ou déjà utilisé\\E${'$'}")
    fun etape074() = handler.step("un code d'invitation inconnu ou déjà utilisé")

    @Given("^\\Qun code d'invitation valide et non utilisé\\E${'$'}")
    fun etape075() = handler.step("un code d'invitation valide et non utilisé")

    @Given("^\\Qun compte de randonneur est créé avec une adhésion active\\E${'$'}")
    fun etape076() = handler.step("un compte de randonneur est créé avec une adhésion active")

    @Given("^\\Qun courriel contenant le motif est demandé pour chaque inscrit\\E${'$'}")
    fun etape077() = handler.step("un courriel contenant le motif est demandé pour chaque inscrit")

    @Given("^\\Qun courriel de confirmation est demandé\\E${'$'}")
    fun etape078() = handler.step("un courriel de confirmation est demandé")

    @Given("^\\Qun courriel de promotion est demandé\\E${'$'}")
    fun etape079() = handler.step("un courriel de promotion est demandé")

    @Given("^\\Qun identifiant unique est attribué à la randonnée\\E${'$'}")
    fun etape080() = handler.step("un identifiant unique est attribué à la randonnée")

    @Given("^\\Qun membre adulte soumet ses données obligatoires et accepte la décharge\\E${'$'}")
    fun etape081() = handler.step("un membre adulte soumet ses données obligatoires et accepte la décharge")

    @Given("^\\Qun membre tente de s'enregistrer\\E${'$'}")
    fun etape082() = handler.step("un membre tente de s'enregistrer")

    @Given("^\\Qun membre âgé de moins de 18 ans\\E${'$'}")
    fun etape083() = handler.step("un membre âgé de moins de 18 ans")

    @Given("^\\Qun niveau d'organisateur suffisant pour la difficulté du sentier\\E${'$'}")
    fun etape084() = handler.step("un niveau d'organisateur suffisant pour la difficulté du sentier")

    @Given("^\\Qun organisateur authentifié dont le certificat est valide à la date prévue\\E${'$'}")
    fun etape085() = handler.step("un organisateur authentifié dont le certificat est valide à la date prévue")

    @Given("^\\Qun organisateur dont le certificat expire avant la date prévue\\E${'$'}")
    fun etape086() = handler.step("un organisateur dont le certificat expire avant la date prévue")

    @Given("^\\Qun organisateur et un sentier admissibles\\E${'$'}")
    fun etape087() = handler.step("un organisateur et un sentier admissibles")

    @Given("^\\Qun organisateur non administrateur tente de l'annuler\\E${'$'}")
    fun etape088() = handler.step("un organisateur non administrateur tente de l'annuler")

    @Given("^\\Qun organisateur tente d'y créer une randonnée\\E${'$'}")
    fun etape089() = handler.step("un organisateur tente d'y créer une randonnée")

    @Given("^\\Qun randonneur annule son inscription confirmée avant la limite\\E${'$'}")
    fun etape090() = handler.step("un randonneur annule son inscription confirmée avant la limite")

    @Given("^\\Qun randonneur authentifié avec un profil existant\\E${'$'}")
    fun etape091() = handler.step("un randonneur authentifié avec un profil existant")

    @Given("^\\Qun randonneur authentifié sans droit d'administration\\E${'$'}")
    fun etape092() = handler.step("un randonneur authentifié sans droit d'administration")

    @Given("^\\Qun randonneur authentifié sans rôle d'administrateur\\E${'$'}")
    fun etape093() = handler.step("un randonneur authentifié sans rôle d'administrateur")

    @Given("^\\Qun randonneur avec une adhésion active\\E${'$'}")
    fun etape094() = handler.step("un randonneur avec une adhésion active")

    @Given("^\\Qun randonneur connecté admissible sans inscription à cette randonnée\\E${'$'}")
    fun etape095() = handler.step("un randonneur connecté admissible sans inscription à cette randonnée")

    @Given("^\\Qun randonneur connecté dont l'adhésion est active\\E${'$'}")
    fun etape096() = handler.step("un randonneur connecté dont l'adhésion est active")

    @Given("^\\Qun randonneur demande l'annulation de son inscription\\E${'$'}")
    fun etape097() = handler.step("un randonneur demande l'annulation de son inscription")

    @Given("^\\Qun randonneur dont l'adhésion est suspendue\\E${'$'}")
    fun etape098() = handler.step("un randonneur dont l'adhésion est suspendue")

    @Given("^\\Qun randonneur déjà inscrit à une randonnée\\E${'$'}")
    fun etape099() = handler.step("un randonneur déjà inscrit à une randonnée")

    @Given("^\\Qun sentier CCN non admissible à la date demandée\\E${'$'}")
    fun etape100() = handler.step("un sentier CCN non admissible à la date demandée")

    @Given("^\\Qun sentier CCN où la randonnée est permise, ouvert à la saison choisie\\E${'$'}")
    fun etape101() = handler.step("un sentier CCN où la randonnée est permise, ouvert à la saison choisie")

    @Given("^\\Qun visiteur demande le sentier « Sentier A », une date et la difficulté « FACILE »\\E${'$'}")
    fun etape102() = handler.step("un visiteur demande le sentier « Sentier A », une date et la difficulté « FACILE »")

    @Given("^\\Qun visiteur parcourt les randonnées avec l'option « inclure les randonnées complètes »\\E${'$'}")
    fun etape103() = handler.step("un visiteur parcourt les randonnées avec l'option « inclure les randonnées complètes »")

    @Given("^\\Qun visiteur parcourt les randonnées sans filtre\\E${'$'}")
    fun etape104() = handler.step("un visiteur parcourt les randonnées sans filtre")

    @Given("^\\Qune adresse courriel non enregistrée\\E${'$'}")
    fun etape105() = handler.step("une adresse courriel non enregistrée")

    @Given("^\\Qune inscription confirmée et deux inscriptions en attente ordonnées\\E${'$'}")
    fun etape106() = handler.step("une inscription confirmée et deux inscriptions en attente ordonnées")

    @Given("^\\Qune randonnée admissible ouverte avec une place restante\\E${'$'}")
    fun etape107() = handler.step("une randonnée admissible ouverte avec une place restante")

    @Given("^\\Qune randonnée annulée avant la date limite\\E${'$'}")
    fun etape108() = handler.step("une randonnée annulée avant la date limite")

    @Given("^\\Qune randonnée complète avant la date limite d'inscription\\E${'$'}")
    fun etape109() = handler.step("une randonnée complète avant la date limite d'inscription")

    @Given("^\\Qune randonnée complète avant sa date limite\\E${'$'}")
    fun etape110() = handler.step("une randonnée complète avant sa date limite")

    @Given("^\\Qune randonnée complète dont la date limite d'inscription n'est pas atteinte\\E${'$'}")
    fun etape111() = handler.step("une randonnée complète dont la date limite d'inscription n'est pas atteinte")

    @Given("^\\Qune randonnée complète sans liste d'attente\\E${'$'}")
    fun etape112() = handler.step("une randonnée complète sans liste d'attente")

    @Given("^\\Qune randonnée dont la date de début est passée\\E${'$'}")
    fun etape113() = handler.step("une randonnée dont la date de début est passée")

    @Given("^\\Qune randonnée dont la date limite d'inscription est passée\\E${'$'}")
    fun etape114() = handler.step("une randonnée dont la date limite d'inscription est passée")

    @Given("^\\Qune randonnée future avec des inscrits confirmés et en attente\\E${'$'}")
    fun etape115() = handler.step("une randonnée future avec des inscrits confirmés et en attente")

    @Given("^\\Qune randonnée future créée par un autre organisateur\\E${'$'}")
    fun etape116() = handler.step("une randonnée future créée par un autre organisateur")

    @Given("^\\Qune randonnée ouverte ou complète\\E${'$'}")
    fun etape117() = handler.step("une randonnée ouverte ou complète")

    @Given("^\\Qune randonnée prévue le lendemain avec des inscriptions confirmées\\E${'$'}")
    fun etape118() = handler.step("une randonnée prévue le lendemain avec des inscriptions confirmées")

    @Given("^\\Qune randonnée prévue le lendemain avec une inscription confirmée\\E${'$'}")
    fun etape119() = handler.step("une randonnée prévue le lendemain avec une inscription confirmée")

}

```

## `src/test/kotlin/ca/uottawa/seg3102/carhms/contracts/Steps.kt`

```kotlin
package ca.uottawa.seg3102.carhms.contracts

import ca.uottawa.seg3102.carhms.application.dtos.queries.*
import ca.uottawa.seg3102.carhms.application.dtos.results.*
import ca.uottawa.seg3102.carhms.domain.common.*
import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.identity.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.notifications.*
import ca.uottawa.seg3102.carhms.domain.registrations.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import java.time.LocalDate
import java.util.UUID

/**
 * Définitions des étapes du livrable 1. Une seule expression régulière route chaque
 * texte et rejette explicitement toute étape inconnue (aucun scénario ne passe silencieusement).
 */
class Steps {
    private val w = World() // Nouveau contexte par scénario Cucumber
    private var resultId: UUID? = null
    private var enrollment: RegistrationResultDto? = null
    private var found: List<HikeSummaryDto> = emptyList()
    private var failed: Throwable? = null
    private var priorCount = 0
    private var selectedRegistration: UUID? = null
    private var selectedMember = w.hiker
    private var lastQuery: CreateHikeQuery? = null

    private fun attempt(action: () -> Unit) {
        failed = runCatching(action).exceptionOrNull()
    }
    private fun requireSuccess() = check(failed == null) { "Erreur inattendue : ${failed?.message}" }
    private fun requireFailure() = check(failed != null) { "La commande aurait dû échouer" }

    private fun registrationQuery() = RegisterHikerQuery(
        "INVIT-2026", "nouveau@example.test", "motdepasse123", "Nouveau Membre",
        "613-555-1234", "Ottawa", LocalDate.of(2000, 1, 1), "Contact Urgence",
        "613-555-9999", SkillLevel.BEGINNER, true
    )
    private fun createQuery() = CreateHikeQuery(w.organizer, "Nouvelle randonnée",
        "Sortie organisée", w.trailId, w.time.plusDays(8), 120, w.time.plusDays(3), 4)
    private fun currentHike() = w.hikes[w.hikeId]!!

    // L'annotation Cucumber est la même pour Étant donné, Quand, Alors et Et.
    // En Gherkin, le mot-clé n'intervient pas dans la correspondance des étapes.
    fun step(text: String) {
        when (text) {
            // Parcourir
            "des randonnées ouvertes et une randonnée annulée" -> {
                w.hikes[UUID(0, 51)] = currentHike().copy(id = UUID(0, 51), startAt = w.time.plusDays(2))
                w.hikes[UUID(0, 52)] = currentHike().copy(id = UUID(0, 52), status = HikeStatus.CANCELLED, startAt = w.time.plusDays(1))
            }
            "des randonnées sur plusieurs sentiers et à diverses dates" -> {
                w.trails["B"] = Trail("B", "Sentier B", TrailDifficulty.DIFFICULT, true, TrailSeason.YEAR_ROUND, "Départ B")
                w.hikes[UUID(0, 53)] = currentHike().copy(id = UUID(0, 53), trailId = "B", startAt = w.time.plusDays(9))
            }
            "une randonnée complète dont la date limite d'inscription n'est pas atteinte" -> w.full()
            "un visiteur parcourt les randonnées sans filtre" -> found = w.browse.browse(BrowseHikesQuery())
            "un visiteur demande le sentier « Sentier A », une date et la difficulté « FACILE »" ->
                found = w.browse.browse(BrowseHikesQuery("Sentier A", currentHike().startAt.toLocalDate(), TrailDifficulty.EASY))
            "un visiteur parcourt les randonnées avec l'option « inclure les randonnées complètes »" ->
                found = w.browse.browse(BrowseHikesQuery(includeFull = true))
            "les randonnées ouvertes sont présentées par date croissante" -> {
                check(found.all { it.status == HikeStatus.OPEN }); check(found.map { it.startsAt } == found.map { it.startsAt }.sorted())
            }
            "la randonnée annulée n'est pas présentée" -> check(found.none { it.status == HikeStatus.CANCELLED })
            "le nom du sentier, l'organisateur et les places disponibles sont indiqués" ->
                check(found.all { it.trailName.isNotBlank() && it.organizerName.isNotBlank() && it.availablePlaces >= 0 })
            "seules les randonnées correspondant aux trois filtres sont présentées" ->
                check(found.size == 1 && found.all { it.trailName == "Sentier A" && it.difficulty == TrailDifficulty.EASY })
            "la randonnée complète est affichée avec zéro place disponible" ->
                check(found.any { it.status == HikeStatus.FULL && it.availablePlaces == 0 })

            // Enregistrer un randonneur
            "un code d'invitation valide et non utilisé", "une adresse courriel non enregistrée" -> Unit
            "un membre âgé de moins de 18 ans" -> Unit
            "un code d'invitation inconnu ou déjà utilisé" -> w.invitations.clear()
            "un membre adulte soumet ses données obligatoires et accepte la décharge" -> attempt { resultId = w.register.register(registrationQuery()) }
            "le membre soumet ses données sans consentement du tuteur légal" -> attempt {
                w.register.register(registrationQuery().copy(birthDate = LocalDate.of(2012, 1, 1), guardianName = null, guardianAcceptedWaiver = false))
            }
            "un membre tente de s'enregistrer" -> attempt { w.register.register(registrationQuery()) }
            "un compte de randonneur est créé avec une adhésion active" -> {
                requireSuccess(); check(resultId != null && w.members[resultId]?.membership == MembershipStatus.ACTIVE)
            }
            "le code d'invitation ne peut plus servir à une autre inscription" -> check("INVIT-2026" !in w.invitations)
            "la création du compte est refusée", "aucun compte de randonneur n'est créé" -> {
                requireFailure(); check(w.members.size == 6)
            }
            "le système demande le nom du tuteur et son acceptation de la décharge" ->
                check(failed?.message?.contains("tuteur") == true)

            // Inscription à une randonnée
            "un randonneur connecté dont l'adhésion est active" -> Unit
            "une randonnée admissible ouverte avec une place restante" -> w.seedRegistration(w.secondHiker, RegistrationStatus.CONFIRMED)
            "la date limite d'inscription n'est pas atteinte" -> check(w.time.isBefore(currentHike().deadline))
            "une randonnée complète avant sa date limite" -> w.full()
            "un randonneur connecté admissible sans inscription à cette randonnée" -> Unit
            "un randonneur dont l'adhésion est suspendue" -> w.members[w.hiker]!!.membership = MembershipStatus.SUSPENDED
            "un randonneur déjà inscrit à une randonnée" -> w.seedRegistration(w.hiker, RegistrationStatus.CONFIRMED)
            "le randonneur s'inscrit à la randonnée", "le randonneur demande son inscription" -> attempt {
                enrollment = w.signUp.signUp(SignUpForHikeQuery(w.hiker, w.hikeId))
            }
            "le randonneur tente de s'inscrire à une randonnée", "il tente de s'y inscrire une deuxième fois" -> attempt {
                w.signUp.signUp(SignUpForHikeQuery(w.hiker, w.hikeId))
            }
            "son inscription est confirmée et horodatée" -> {
                requireSuccess(); check(enrollment?.status == RegistrationStatus.CONFIRMED)
                check(w.registrations[enrollment!!.registrationId]?.registeredAt == w.time)
            }
            "la randonnée devient complète" -> check(currentHike().status == HikeStatus.FULL)
            "un courriel de confirmation est demandé" -> check(w.emails.any { it.body.contains("confirmée") })
            "il rejoint la fin de la liste d'attente horodatée" -> {
                requireSuccess(); check(enrollment?.status == RegistrationStatus.WAITLISTED)
                check(enrollment?.waitlistPosition == w.registrationFacade.waiting(w.hikeId).size)
            }
            "sa position lui est communiquée" -> check(w.emails.any { it.body.contains("Position") })
            "l'inscription est refusée" -> requireFailure()
            "aucune deuxième inscription active n'est créée" -> {
                requireFailure(); check(w.registrationFacade.forHike(w.hikeId).count { it.hikerId == w.hiker && it.status != RegistrationStatus.CANCELLED } == 1)
            }

            // Annuler une inscription
            "une randonnée complète avant la date limite d'inscription" -> w.full()
            "une inscription confirmée et deux inscriptions en attente ordonnées" -> {
                w.registrations.clear()
                w.hikes[w.hikeId] = currentHike().copy(capacity = 1, status = HikeStatus.FULL)
                val r = w.seedRegistration(w.hiker, RegistrationStatus.CONFIRMED, w.time.minusMinutes(3))
                selectedRegistration = r.id; selectedMember = w.hiker
                w.seedRegistration(w.secondHiker, RegistrationStatus.WAITLISTED, w.time.minusMinutes(2))
                w.seedRegistration(w.thirdHiker, RegistrationStatus.WAITLISTED, w.time.minusMinutes(1))
            }
            "une randonnée complète sans liste d'attente" -> {
                w.full(); selectedMember = w.secondHiker
                selectedRegistration = w.registrations.values.first { it.hikerId == selectedMember }.id
            }
            "une randonnée dont la date limite d'inscription est passée" -> {
                selectedRegistration = w.seedRegistration(w.hiker, RegistrationStatus.CONFIRMED).id
                w.time = currentHike().deadline.plusMinutes(1)
            }
            "le titulaire de la place confirmée annule son inscription",
            "un randonneur annule son inscription confirmée avant la limite" -> attempt {
                w.cancelSignUp.cancel(CancelSignUpQuery(selectedMember, selectedRegistration!!))
            }
            "un randonneur demande l'annulation de son inscription" -> attempt {
                w.cancelSignUp.cancel(CancelSignUpQuery(w.hiker, selectedRegistration!!))
            }
            "l'inscription du titulaire passe à « ANNULÉE »" -> check(w.registrations[selectedRegistration]?.status == RegistrationStatus.CANCELLED)
            "la première inscription en attente passe à « CONFIRMÉE »" ->
                check(w.registrations.values.any { it.hikerId == w.secondHiker && it.status == RegistrationStatus.CONFIRMED })
            "un courriel de promotion est demandé" -> check(w.emails.any { it.subject.contains("Place confirmée") })
            "la seconde inscription conserve sa place dans la file" ->
                check(w.registrations.values.any { it.hikerId == w.thirdHiker && it.status == RegistrationStatus.WAITLISTED })
            "la randonnée redevient ouverte" -> { requireSuccess(); check(currentHike().status == HikeStatus.OPEN) }
            "l'annulation est refusée et l'inscription ne change pas" -> {
                requireFailure(); check(w.registrations[selectedRegistration]?.status == RegistrationStatus.CONFIRMED)
            }

            // Modifier le profil
            "un randonneur authentifié avec un profil existant", "un randonneur authentifié sans droit d'administration" -> Unit
            "il soumet un numéro de téléphone et une adresse valides" -> attempt {
                w.update.updateProfile(UpdateHikerProfileQuery(w.hiker, w.hiker, "Nom modifié", "613-555-3333",
                    "Adresse modifiée", "Contact", "613-555-1234", SkillLevel.INTERMEDIATE))
            }
            "il demande de modifier le profil d'un autre randonneur" -> attempt {
                w.update.updateProfile(UpdateHikerProfileQuery(w.hiker, w.secondHiker, "Fraude", "123",
                    "Adresse", "Contact", "456", SkillLevel.EXPERT))
            }
            "ses informations personnelles sont mises à jour" -> {
                requireSuccess(); check(w.members[w.hiker]?.fullName == "Nom modifié")
                check(w.published.any { it is MemberChanged && it.change == "PROFILE_UPDATED" })
            }
            "l'opération est refusée" -> requireFailure()

            // Modifier une adhésion
            "un administrateur authentifié et un randonneur actif", "un randonneur authentifié sans rôle d'administrateur" -> Unit
            "l'administrateur place son adhésion au statut « SUSPENDUE »" -> attempt {
                w.update.updateMembershipStatus(UpdateMembershipStatusQuery(w.administrator, w.hiker, MembershipStatus.SUSPENDED))
            }
            "il tente de modifier un statut d'adhésion" -> attempt {
                w.update.updateMembershipStatus(UpdateMembershipStatusQuery(w.hiker, w.secondHiker, MembershipStatus.SUSPENDED))
            }
            "le nouveau statut est enregistré" -> { requireSuccess(); check(w.members[w.hiker]?.membership == MembershipStatus.SUSPENDED) }
            "le randonneur ne peut plus effectuer de nouvelle inscription" -> {
                check(runCatching { w.signUp.signUp(SignUpForHikeQuery(w.hiker, w.hikeId)) }.isFailure)
            }

            // Approuver un organisateur
            "un administrateur authentifié", "un randonneur avec une adhésion active" -> Unit
            "l'administrateur fournit un certificat numéroté, des dates valides et un niveau maximal" -> attempt {
                w.update.approveOrganizer(ApproveOrganizerQuery(w.administrator, w.hiker,
                    "CERT-100", w.time.toLocalDate().minusDays(3), w.time.toLocalDate().plusDays(40), TrailDifficulty.DIFFICULT))
            }
            "il indique une expiration antérieure à la délivrance" -> attempt {
                w.update.approveOrganizer(ApproveOrganizerQuery(w.administrator, w.hiker,
                    "CERT-INVALID", w.time.toLocalDate(), w.time.toLocalDate().minusDays(1), TrailDifficulty.EASY))
            }
            "les détails de certification sont enregistrés" -> {
                requireSuccess(); check(w.members[w.hiker]?.certificate?.number == "CERT-100")
            }
            "le randonneur devient organisateur de randonnée" ->
                check(Role.ORGANIZER in w.permissions[w.hiker]!!.roles)
            "la certification n'est pas enregistrée" -> { requireFailure(); check(w.members[w.hiker]?.certificate == null) }

            // Fermer
            "une randonnée ouverte ou complète" -> Unit
            "la date limite d'inscription est atteinte" -> { w.time = currentHike().deadline }
            "une randonnée annulée avant la date limite" -> {
                currentHike().status = HikeStatus.CANCELLED; w.time = currentHike().deadline
            }
            "le système exécute la fermeture automatique", "le système vérifie les fermetures à effectuer" -> attempt {
                w.close.close(CloseHikeQuery(w.hikeId))
            }
            "la randonnée passe au statut « FERMÉE »" -> { requireSuccess(); check(currentHike().status == HikeStatus.CLOSED) }
            "l'auteur de la transition est enregistré comme « SYSTEM »" ->
                check(w.published.any { it is HikeChanged && it.change == HikeStatus.CLOSED && it.actorId == "SYSTEM" })
            "aucune nouvelle inscription ni annulation n'est acceptée" -> {
                check(runCatching { w.signUp.signUp(SignUpForHikeQuery(w.hiker, w.hikeId)) }.isFailure)
                val existing = w.seedRegistration(w.hiker, RegistrationStatus.CONFIRMED)
                check(runCatching { w.cancelSignUp.cancel(CancelSignUpQuery(w.hiker, existing.id)) }.isFailure)
            }
            "le statut de la randonnée reste « ANNULÉE »" -> { requireSuccess(); check(currentHike().status == HikeStatus.CANCELLED) }

            // Envoyer des rappels
            "une randonnée prévue le lendemain avec des inscriptions confirmées" -> {
                w.hikes[w.hikeId] = currentHike().copy(startAt = w.time.plusDays(1))
                w.seedRegistration(w.hiker, RegistrationStatus.CONFIRMED)
                w.seedRegistration(w.secondHiker, RegistrationStatus.CONFIRMED)
                w.seedRegistration(w.thirdHiker, RegistrationStatus.WAITLISTED)
            }
            "une randonnée prévue le lendemain avec une inscription confirmée" -> {
                w.hikes[w.hikeId] = currentHike().copy(startAt = w.time.plusDays(1))
                w.seedRegistration(w.hiker, RegistrationStatus.CONFIRMED)
            }
            "le service météorologique annonce de la pluie au point de départ" -> w.forecast = Forecast(rainExpected = true)
            "le service météorologique est indisponible" -> w.weatherFails = true
            "le système prépare les rappels", "le système prépare le rappel" -> attempt { w.remind.send(SendHikeReminderQuery(w.hikeId)) }
            "chaque inscrit confirmé reçoit un rappel avec les détails de la randonnée" -> {
                requireSuccess(); check(w.emails.size == 2)
                check(w.emails.all { it.body.contains("Sentier A") && it.body.contains("Stationnement A") })
            }
            "le message contient un avertissement météorologique" -> check(w.emails.all { it.body.contains("pluie ou neige") })
            "aucun inscrit uniquement en attente ne reçoit ce rappel" ->
                check(w.emails.none { it.recipient == w.members[w.thirdHiker]!!.email })
            "le rappel est envoyé sans avertissement météorologique" -> {
                requireSuccess(); check(w.emails.size == 1 && w.emails.none { it.body.contains("pluie ou neige") })
            }

            // Créer une randonnée
            "un organisateur authentifié dont le certificat est valide à la date prévue",
            "un sentier CCN où la randonnée est permise, ouvert à la saison choisie",
            "un niveau d'organisateur suffisant pour la difficulté du sentier" -> Unit
            "un organisateur dont le certificat expire avant la date prévue" -> {
                w.members[w.organizer]!!.certificate = w.members[w.organizer]!!.certificate!!.copy(
                    expiresAt = w.time.toLocalDate().minusDays(1))
            }
            "un sentier CCN non admissible à la date demandée" -> {
                w.trails[w.trailId] = w.trails[w.trailId]!!.copy(hikingAllowed = false)
            }
            "un organisateur et un sentier admissibles" -> Unit
            "l'organisateur soumet un titre, une description, un horaire, une durée et une capacité valides",
            "il tente de créer la randonnée", "un organisateur tente d'y créer une randonnée" -> attempt {
                lastQuery = createQuery(); resultId = w.create.create(lastQuery!!)
            }
            "la date limite d'inscription se situe dans les 14 jours précédant le départ" -> {
                check(lastQuery != null && !lastQuery!!.registrationDeadline.isBefore(lastQuery!!.startAt.minusDays(14)))
            }
            "la date limite est fixée à 15 jours avant le départ" -> attempt {
                lastQuery = createQuery().copy(startAt = w.time.plusDays(18), registrationDeadline = w.time.plusDays(3))
                resultId = w.create.create(lastQuery!!)
            }
            "un identifiant unique est attribué à la randonnée" -> { requireSuccess(); check(resultId != null && w.hikes.containsKey(resultId)) }
            "son statut initial est « OUVERTE »" -> check(w.hikes[resultId]?.status == HikeStatus.OPEN)
            "son créateur est enregistré" -> check(w.hikes[resultId]?.organizerId == w.organizer)
            "aucune randonnée n'est créée", "la création est refusée" -> {
                requireFailure(); check(w.hikes.size == 1 && resultId == null)
            }

            // Annuler une randonnée
            "une randonnée future avec des inscrits confirmés et en attente" -> {
                w.full(); w.seedRegistration(w.hiker, RegistrationStatus.WAITLISTED)
            }
            "une randonnée future créée par un autre organisateur" -> Unit
            "une randonnée dont la date de début est passée" -> { w.time = currentHike().startAt.plusHours(1) }
            "l'administrateur annule la randonnée avec un motif non vide" -> attempt {
                w.cancelHike.cancel(CancelHikeQuery(w.hikeId, w.administrator, "Mauvais temps"))
            }
            "un organisateur non administrateur tente de l'annuler" -> attempt {
                w.cancelHike.cancel(CancelHikeQuery(w.hikeId, w.otherOrganizer, "Indisponibilité"))
            }
            "son organisateur demande son annulation" -> attempt {
                w.cancelHike.cancel(CancelHikeQuery(w.hikeId, w.organizer, "Retard"))
            }
            "le statut de la randonnée devient « ANNULÉE »" -> { requireSuccess(); check(currentHike().status == HikeStatus.CANCELLED) }
            "toutes les inscriptions confirmées et en attente deviennent « ANNULÉE »" ->
                check(w.registrations.values.all { it.status == RegistrationStatus.CANCELLED })
            "un courriel contenant le motif est demandé pour chaque inscrit" ->
                check(w.emails.size == 3 && w.emails.all { it.body.contains("Mauvais temps") })
            "l'identité de l'administrateur est enregistrée" ->
                check(w.published.any { it is HikeChanged && it.change == HikeStatus.CANCELLED && it.actorId == w.administrator.toString() })
            "l'annulation est refusée" -> { requireFailure(); check(currentHike().status != HikeStatus.CANCELLED) }

            else -> error("Étape Cucumber non implémentée : « $text »")
        }
    }
}

```

## `src/test/kotlin/ca/uottawa/seg3102/carhms/contracts/World.kt`

```kotlin
package ca.uottawa.seg3102.carhms.contracts

import ca.uottawa.seg3102.carhms.application.services.*
import ca.uottawa.seg3102.carhms.application.usecases.implementation.*
import ca.uottawa.seg3102.carhms.domain.common.*
import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.identity.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.notifications.*
import ca.uottawa.seg3102.carhms.domain.registrations.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

/** Doubles de test, dans src/test uniquement. Ils ne remplacent pas les dépôts réels du livrable 3. */
class World {
    val administrator = UUID(0, 1)
    val organizer = UUID(0, 2)
    val hiker = UUID(0, 3)
    val secondHiker = UUID(0, 4)
    val thirdHiker = UUID(0, 5)
    val otherOrganizer = UUID(0, 6)
    val hikeId = UUID(0, 40)
    val trailId = "A"
    var time = OffsetDateTime.parse("2026-11-09T12:00:00-05:00")
    val clock = TimeProvider { time }
    val published = mutableListOf<DomainEvent>()
    val publisher = DomainEventPublisher { published.add(it) }
    val permissions = mutableMapOf<UUID, UserPermissions>()
    val identity = IdentityFacade(object : IdentityDirectory {
        override fun findActor(id: UUID) = permissions[id]
        override fun grant(id: UUID, role: Role) {
            val current = permissions[id]
            permissions[id] = UserPermissions(id, (current?.roles ?: emptySet()) + role)
        }
    })
    val members = linkedMapOf<UUID, Member>()
    val memberRepository = object : MemberRepository {
        override fun byId(id: UUID) = members[id]
        override fun byEmail(email: String) = members.values.firstOrNull { it.email == email }
        override fun save(member: Member) { members[member.id] = member }
    }
    val invitations = mutableSetOf("INVIT-2026")
    val invitationCodes = object : InvitationCodes {
        override fun consume(code: String) = invitations.remove(code)
    }
    val memberFactory = object : MemberFactory {
        override fun create(data: NewMember) = Member(UUID.randomUUID(), data.email, data.fullName,
            data.telephone, data.address, data.birthDate, data.emergencyName,
            data.emergencyPhone, data.skill)
    }
    val memberFacade = MemberFacade(memberRepository, memberFactory, invitationCodes, identity, publisher, clock)
    val trails = linkedMapOf<String, Trail>()
    val trailRepository = object : TrailRepository {
        override fun findById(id: String) = trails[id]
        override fun findAll() = trails.values.toList()
    }
    val trailFacade = TrailFacade(trailRepository)
    val hikes = linkedMapOf<UUID, Hike>()
    val hikeRepository = object : HikeRepository {
        override fun byId(id: UUID) = hikes[id]
        override fun all() = hikes.values.toList()
        override fun save(hike: Hike) { hikes[hike.id] = hike }
    }
    val hikeFactory = object : HikeFactory {
        override fun create(data: NewHike): Hike = Hike(UUID.randomUUID(), data.organizerId,
            data.title, data.description, data.trailId, data.startAt,
            data.durationMinutes, data.deadline, data.capacity)
    }
    val hikeFacade = HikeFacade(hikeRepository, hikeFactory, trailFacade, memberFacade,
        identity, publisher, clock)
    val registrations = linkedMapOf<UUID, Registration>()
    val registrationRepository = object : RegistrationRepository {
        override fun byId(id: UUID) = registrations[id]
        override fun forHike(hikeId: UUID) = registrations.values.filter { it.hikeId == hikeId }
        override fun save(registration: Registration) { registrations[registration.id] = registration }
    }
    val registrationFactory = object : RegistrationFactory {
        override fun create(hikerId: UUID, hikeId: UUID, at: OffsetDateTime,
            status: RegistrationStatus) = Registration(UUID.randomUUID(), hikerId, hikeId, at, status)
    }
    val registrationFacade = RegistrationFacade(registrationRepository, registrationFactory,
        hikeFacade, memberFacade, trailFacade, identity, publisher, clock)
    val emails = mutableListOf<EmailMessage>()
    val emailService = EmailService { emails.add(it) }
    var forecast: Forecast? = Forecast()
    var weatherFails = false
    val weatherService = WeatherService { _ ->
        if (weatherFails) error("Service météo indisponible") else forecast
    }
    val credentials = mutableMapOf<UUID, String>()
    val credentialService = CredentialService { id, _ -> credentials[id] = "hachage simulé (aucun mot de passe brut stocké)" }
    val notificationFacade = NotificationFacade(publisher, clock)
    val browse = BrowseHikesImpl(hikeFacade, trailFacade, registrationFacade, memberFacade)
    val register = RegisterHikerImpl(memberFacade, credentialService)
    val signUp = SignUpForHikeImpl(registrationFacade, memberFacade, emailService, notificationFacade)
    val cancelSignUp = CancelSignUpImpl(registrationFacade, memberFacade, emailService, notificationFacade)
    val update = UpdateHikerImpl(memberFacade)
    val close = CloseHikeImpl(hikeFacade)
    val remind = SendHikeReminderImpl(hikeFacade, registrationFacade, memberFacade,
        trailFacade, weatherService, emailService, notificationFacade, clock)
    val create = CreateHikeImpl(hikeFacade)
    val cancelHike = CancelHikeImpl(hikeFacade, registrationFacade, memberFacade, emailService, notificationFacade)

    init {
        permissions[administrator] = UserPermissions(administrator, setOf(Role.ADMINISTRATOR, Role.HIKER))
        permissions[organizer] = UserPermissions(organizer, setOf(Role.ORGANIZER, Role.HIKER))
        permissions[otherOrganizer] = UserPermissions(otherOrganizer, setOf(Role.ORGANIZER, Role.HIKER))
        for (id in listOf(hiker, secondHiker, thirdHiker)) permissions[id] = UserPermissions(id, setOf(Role.HIKER))
        for (id in listOf(administrator, organizer, otherOrganizer, hiker, secondHiker, thirdHiker)) {
            val cert = if (id == organizer || id == otherOrganizer) OrganizerCertificate(
                "CERT-${id}", time.toLocalDate().minusDays(30), time.toLocalDate().plusDays(60), TrailDifficulty.VERY_DIFFICULT
            ) else null
            members[id] = Member(id, "${id.leastSignificantBits}@example.test", "Randonneur ${id.leastSignificantBits}",
                "613-555-0000", "Ottawa", LocalDate.of(2000, 1, 1), "Urgence", "613-555-1111",
                SkillLevel.INTERMEDIATE, MembershipStatus.ACTIVE, cert)
        }
        trails[trailId] = Trail(trailId, "Sentier A", TrailDifficulty.EASY, true,
            TrailSeason.YEAR_ROUND, "Stationnement A")
        hikes[hikeId] = Hike(hikeId, organizer, "Randonnée A", "Sortie du club", trailId,
            time.plusDays(7), 120, time.plusDays(5), 2)
    }

    fun seedRegistration(member: UUID, status: RegistrationStatus, at: OffsetDateTime = time): Registration {
        val r = Registration(UUID.randomUUID(), member, hikeId, at, status)
        registrations[r.id] = r
        return r
    }
    fun full() {
        hikes[hikeId]!!.status = HikeStatus.FULL
        if (registrationFacade.confirmed(hikeId).size < 2) {
            seedRegistration(secondHiker, RegistrationStatus.CONFIRMED, time.minusMinutes(2))
            seedRegistration(thirdHiker, RegistrationStatus.CONFIRMED, time.minusMinutes(1))
        }
    }
}

```

## `src/test/resources/contracts/annuler_inscription.feature`

```gherkin
# language: fr
Fonctionnalité: Annuler une inscription
  Une annulation confirme la désinscription et peut libérer une place.

  Scénario: Promouvoir la première personne en attente
    Étant donné une randonnée complète avant la date limite d'inscription
    Et une inscription confirmée et deux inscriptions en attente ordonnées
    Quand le titulaire de la place confirmée annule son inscription
    Alors l'inscription du titulaire passe à « ANNULÉE »
    Et la première inscription en attente passe à « CONFIRMÉE »
    Et un courriel de promotion est demandé
    Et la seconde inscription conserve sa place dans la file

  Scénario: Redevenir ouverte lorsqu'aucune personne n'attend
    Étant donné une randonnée complète sans liste d'attente
    Quand un randonneur annule son inscription confirmée avant la limite
    Alors la randonnée redevient ouverte

  Scénario: Refuser l'annulation après la date limite
    Étant donné une randonnée dont la date limite d'inscription est passée
    Quand un randonneur demande l'annulation de son inscription
    Alors l'annulation est refusée et l'inscription ne change pas

```

## `src/test/resources/contracts/annuler_randonnee.feature`

```gherkin
# language: fr
Fonctionnalité: Annuler une randonnée
  L'organisateur responsable ou un administrateur peut annuler avant le départ.

  Scénario: Annuler une randonnée et prévenir les inscrits
    Étant donné une randonnée future avec des inscrits confirmés et en attente
    Et un administrateur authentifié
    Quand l'administrateur annule la randonnée avec un motif non vide
    Alors le statut de la randonnée devient « ANNULÉE »
    Et toutes les inscriptions confirmées et en attente deviennent « ANNULÉE »
    Et un courriel contenant le motif est demandé pour chaque inscrit
    Et l'identité de l'administrateur est enregistrée

  Scénario: Refuser l'annulation par un organisateur non responsable
    Étant donné une randonnée future créée par un autre organisateur
    Quand un organisateur non administrateur tente de l'annuler
    Alors l'annulation est refusée

  Scénario: Refuser l'annulation après le début
    Étant donné une randonnée dont la date de début est passée
    Quand son organisateur demande son annulation
    Alors l'annulation est refusée

```

## `src/test/resources/contracts/approuver_organisateur.feature`

```gherkin
# language: fr
Fonctionnalité: Approuver un organisateur
  Un administrateur saisit la certification de chef de randonnée.

  Scénario: Accorder le rôle d'organisateur à un membre certifié
    Étant donné un administrateur authentifié
    Et un randonneur avec une adhésion active
    Quand l'administrateur fournit un certificat numéroté, des dates valides et un niveau maximal
    Alors les détails de certification sont enregistrés
    Et le randonneur devient organisateur de randonnée

  Scénario: Refuser une certification dont les dates sont incohérentes
    Étant donné un administrateur authentifié
    Quand il indique une expiration antérieure à la délivrance
    Alors la certification n'est pas enregistrée

```

## `src/test/resources/contracts/creer_randonnee.feature`

```gherkin
# language: fr
Fonctionnalité: Créer une randonnée
  Seul un organisateur qualifié peut publier un événement conforme.

  Scénario: Créer une randonnée admissible
    Étant donné un organisateur authentifié dont le certificat est valide à la date prévue
    Et un sentier CCN où la randonnée est permise, ouvert à la saison choisie
    Et un niveau d'organisateur suffisant pour la difficulté du sentier
    Quand l'organisateur soumet un titre, une description, un horaire, une durée et une capacité valides
    Et la date limite d'inscription se situe dans les 14 jours précédant le départ
    Alors un identifiant unique est attribué à la randonnée
    Et son statut initial est « OUVERTE »
    Et son créateur est enregistré

  Scénario: Rejeter un certificat expiré le jour de la randonnée
    Étant donné un organisateur dont le certificat expire avant la date prévue
    Quand il tente de créer la randonnée
    Alors aucune randonnée n'est créée

  Scénario: Refuser un sentier fermé en saison ou interdit à la randonnée
    Étant donné un sentier CCN non admissible à la date demandée
    Quand un organisateur tente d'y créer une randonnée
    Alors la création est refusée

  Scénario: Refuser une date limite antérieure de plus de 14 jours
    Étant donné un organisateur et un sentier admissibles
    Quand la date limite est fixée à 15 jours avant le départ
    Alors la création est refusée

```

## `src/test/resources/contracts/enregistrer_randonneur.feature`

```gherkin
# language: fr
Fonctionnalité: Enregistrer un randonneur
  Un membre du club utilise un code d'invitation pour ouvrir un compte.

  Scénario: Inscription valide d'un membre adulte
    Étant donné un code d'invitation valide et non utilisé
    Et une adresse courriel non enregistrée
    Quand un membre adulte soumet ses données obligatoires et accepte la décharge
    Alors un compte de randonneur est créé avec une adhésion active
    Et le code d'invitation ne peut plus servir à une autre inscription

  Scénario: Décharge d'un membre mineur
    Étant donné un membre âgé de moins de 18 ans
    Quand le membre soumet ses données sans consentement du tuteur légal
    Alors la création du compte est refusée
    Et le système demande le nom du tuteur et son acceptation de la décharge

  Scénario: Refuser une invitation non valide
    Étant donné un code d'invitation inconnu ou déjà utilisé
    Quand un membre tente de s'enregistrer
    Alors aucun compte de randonneur n'est créé

```

## `src/test/resources/contracts/envoyer_rappel.feature`

```gherkin
# language: fr
Fonctionnalité: Envoyer un rappel de randonnée
  Les inscrits confirmés reçoivent un rappel la veille.

  Scénario: Inclure un avertissement pour pluie ou neige
    Étant donné une randonnée prévue le lendemain avec des inscriptions confirmées
    Et le service météorologique annonce de la pluie au point de départ
    Quand le système prépare les rappels
    Alors chaque inscrit confirmé reçoit un rappel avec les détails de la randonnée
    Et le message contient un avertissement météorologique
    Et aucun inscrit uniquement en attente ne reçoit ce rappel

  Scénario: Envoyer les rappels si la météo est indisponible
    Étant donné une randonnée prévue le lendemain avec une inscription confirmée
    Et le service météorologique est indisponible
    Quand le système prépare le rappel
    Alors le rappel est envoyé sans avertissement météorologique

```

## `src/test/resources/contracts/fermer_randonnee.feature`

```gherkin
# language: fr
Fonctionnalité: Fermer une randonnée
  Le système bloque les mouvements d'inscription dès la date limite.

  Scénario: Fermer automatiquement une randonnée à la date limite
    Étant donné une randonnée ouverte ou complète
    Et la date limite d'inscription est atteinte
    Quand le système exécute la fermeture automatique
    Alors la randonnée passe au statut « FERMÉE »
    Et l'auteur de la transition est enregistré comme « SYSTEM »
    Et aucune nouvelle inscription ni annulation n'est acceptée

  Scénario: Conserver le statut annulé
    Étant donné une randonnée annulée avant la date limite
    Quand le système vérifie les fermetures à effectuer
    Alors le statut de la randonnée reste « ANNULÉE »

```

## `src/test/resources/contracts/mettre_a_jour_adhesion.feature`

```gherkin
# language: fr
Fonctionnalité: Mettre à jour le statut d'adhésion
  Un administrateur peut modifier l'admissibilité d'un membre.

  Scénario: Suspendre une adhésion
    Étant donné un administrateur authentifié et un randonneur actif
    Quand l'administrateur place son adhésion au statut « SUSPENDUE »
    Alors le nouveau statut est enregistré
    Et le randonneur ne peut plus effectuer de nouvelle inscription

  Scénario: Refuser un changement par un randonneur ordinaire
    Étant donné un randonneur authentifié sans rôle d'administrateur
    Quand il tente de modifier un statut d'adhésion
    Alors l'opération est refusée

```

## `src/test/resources/contracts/mettre_a_jour_profil.feature`

```gherkin
# language: fr
Fonctionnalité: Mettre à jour le profil d'un randonneur
  Un randonneur peut modifier ses informations personnelles.

  Scénario: Modifier ses propres coordonnées
    Étant donné un randonneur authentifié avec un profil existant
    Quand il soumet un numéro de téléphone et une adresse valides
    Alors ses informations personnelles sont mises à jour

  Scénario: Interdire la modification du profil d'autrui
    Étant donné un randonneur authentifié sans droit d'administration
    Quand il demande de modifier le profil d'un autre randonneur
    Alors l'opération est refusée

```

## `src/test/resources/contracts/parcourir_randonnees.feature`

```gherkin
# language: fr
Fonctionnalité: Parcourir les randonnées
  Les visiteurs et les membres recherchent les randonnées accessibles.

  Scénario: Consulter les randonnées classées par date
    Étant donné des randonnées ouvertes et une randonnée annulée
    Quand un visiteur parcourt les randonnées sans filtre
    Alors les randonnées ouvertes sont présentées par date croissante
    Et la randonnée annulée n'est pas présentée
    Et le nom du sentier, l'organisateur et les places disponibles sont indiqués

  Scénario: Filtrer les randonnées par sentier, date et difficulté
    Étant donné des randonnées sur plusieurs sentiers et à diverses dates
    Quand un visiteur demande le sentier « Sentier A », une date et la difficulté « FACILE »
    Alors seules les randonnées correspondant aux trois filtres sont présentées

  Scénario: Visualiser une randonnée complète pour rejoindre la liste d'attente
    Étant donné une randonnée complète dont la date limite d'inscription n'est pas atteinte
    Quand un visiteur parcourt les randonnées avec l'option « inclure les randonnées complètes »
    Alors la randonnée complète est affichée avec zéro place disponible

```

## `src/test/resources/contracts/s_inscrire_randonnee.feature`

```gherkin
# language: fr
Fonctionnalité: S'inscrire à une randonnée
  Les membres actifs admissibles prennent une place ou attendent leur tour.

  Scénario: Confirmer une inscription lorsqu'une place existe
    Étant donné un randonneur connecté dont l'adhésion est active
    Et une randonnée admissible ouverte avec une place restante
    Et la date limite d'inscription n'est pas atteinte
    Quand le randonneur s'inscrit à la randonnée
    Alors son inscription est confirmée et horodatée
    Et la randonnée devient complète
    Et un courriel de confirmation est demandé

  Scénario: Ajouter à la liste d'attente dans l'ordre d'arrivée
    Étant donné une randonnée complète avant sa date limite
    Et un randonneur connecté admissible sans inscription à cette randonnée
    Quand le randonneur demande son inscription
    Alors il rejoint la fin de la liste d'attente horodatée
    Et sa position lui est communiquée

  Scénario: Rejeter une difficulté excessive ou une adhésion inactive
    Étant donné un randonneur dont l'adhésion est suspendue
    Quand le randonneur tente de s'inscrire à une randonnée
    Alors l'inscription est refusée

  Scénario: Empêcher les inscriptions en double
    Étant donné un randonneur déjà inscrit à une randonnée
    Quand il tente de s'y inscrire une deuxième fois
    Alors aucune deuxième inscription active n'est créée

```

