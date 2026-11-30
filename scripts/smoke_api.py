#!/usr/bin/env python3
"""Contrôle API non destructif des endpoints, comptes de démonstration uniquement."""
import json, os, sys, urllib.request, http.cookiejar
BASE=os.environ.get('BASE_URL','http://localhost:4200')
PASSWORD=os.environ.get('DEMO_PASSWORD','Demo2026!ChangeMe')
client=urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
csrf=''
def request(method,path,body=None):
    headers={'Accept':'application/json'}
    if body is not None: headers['Content-Type']='application/json'
    if method != 'GET': headers['X-XSRF-TOKEN']=csrf
    req=urllib.request.Request(BASE+path, data=json.dumps(body).encode() if body is not None else (b'' if method=='POST' else None),headers=headers,method=method)
    with client.open(req,timeout=12) as response:
        data=response.read().decode()
        return json.loads(data) if data else None
try:
    print('OK /trails',len(request('GET','/api/trails')))
    print('OK /hikes',len(request('GET','/api/hikes')))
    csrf=request('GET','/api/auth/csrf')['token']
    user=request('POST','/api/auth/login',{'email':'admin@cairn.local','password':PASSWORD})
    assert 'ADMINISTRATOR' in user['roles']; print('OK authentification administrateur')
    assert request('GET','/api/auth/me')['id']==user['id']; print('OK session')
    assert len(request('GET','/api/admin/members'))>=4; print('OK autorisations administrateur')
    request('POST','/api/auth/logout'); print('OK déconnexion')
    print('SUCCÈS : contrôle API de base (à compléter par ./gradlew test)')
except Exception as e:
    print('ÉCHEC :',e,file=sys.stderr);sys.exit(1)
