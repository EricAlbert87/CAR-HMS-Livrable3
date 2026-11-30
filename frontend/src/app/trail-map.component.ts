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
