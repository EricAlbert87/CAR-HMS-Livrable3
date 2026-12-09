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
 hikes:Hike[]=[]; trails:Trail[]=[]; own:Registration[]=[]; ownHikes:Hike[]=[]; adminHikes:Hike[]=[]; adminMembers:Member[]=[];
 approval: {member:Member; certificateNumber:string; issueDate:string; expirationDate:string; maximumDifficulty:string}|null=null;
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
       if(this.isAdmin){
         [this.adminMembers,this.adminHikes]=await Promise.all([
           this.api.get<Member[]>('/admin/members'),this.api.get<Hike[]>('/admin/hikes')
         ]);
       }}
   }catch(e:any){this.error=e?.error?.erreur||e?.message||'Impossible de charger les données.';}
 }
  async login() {
    await this.task(async () => {
        await this.api.csrf();

        try {
            this.user = await this.api.post<User>(
                '/auth/login',
                {
                    email: this.loginEmail.trim(),
                    password: this.loginPassword
                }
            );

            this.loginPassword = '';
            this.tab = 'catalogue';

        } catch (e: any) {
            if (e.status === 401) {
                this.loginPassword = '';
                throw new Error(
                    'Adresse courriel ou mot de passe incorrect. Veuillez réessayer.'
                );
            }
            throw e;
        }
    }, 'Connexion réussie.');
  }
 async logout(){await this.task(async()=>{
     await this.api.post('/auth/logout');this.user=null;this.profile=null;this.own=[];this.ownHikes=[];this.adminHikes=[];this.adminMembers=[];this.approval=null;this.tab='catalogue';
     await this.api.csrf();
   },'Déconnexion réussie.');}
 async register() {
    await this.task(async () => {
        await this.api.csrf();

        await this.api.post(
            '/hikers/register',
            this.registration
        );

        this.loginEmail = this.registration.email.trim();
        this.loginPassword = '';
        this.registration.password = '';
        this.authMode = 'login';

    }, 'Compte créé avec succès. Entrez votre mot de passe pour vous connecter.');
  }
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
 openApproval(member:Member){
   this.approval={member,certificateNumber:'',issueDate:'',expirationDate:'',maximumDifficulty:'EASY'};
 }
 async approve(){
   if(!this.approval)return;
   const {member,...certificate}=this.approval;
   await this.task(async()=>{
      await this.api.post(`/admin/members/${member.id}/organizer`, certificate);
      this.approval=null;
   },'Organisateur approuvé.');
 }
 canCancel(hike:Hike){
   return hike.status!=='CANCELLED' && hike.status!=='COMPLETED' && Date.parse(hike.startsAt)>Date.now();
 }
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
