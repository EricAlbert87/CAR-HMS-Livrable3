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
