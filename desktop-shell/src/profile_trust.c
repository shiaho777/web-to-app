#include <dlfcn.h>
#include <limits.h>
#include <stdint.h>
#include <stdio.h>

typedef struct {
    int type;
    unsigned char *data;
    unsigned int len;
} SECItem;

typedef struct {
    unsigned int sslFlags;
    unsigned int emailFlags;
    unsigned int objectSigningFlags;
} CERTCertTrust;

static void *browser_library(const char *home,const char *file,int flags) {
    char path[PATH_MAX];
    int n=snprintf(path,sizeof(path),"%s/%s",home,file);
    if (n<=0 || n>=sizeof(path)) return NULL;
    return dlopen(path,flags);
}

#define LOAD(result,name,parameters) result (*name) parameters=dlsym(library,#name); if (!name) return __LINE__

int wta_nss_trust(const char *home,const char *directory,const unsigned char *bytes,uint32_t length) {
    static void *library;
    if (!library) {
        if (!browser_library(home,"libmozglue.dylib",RTLD_NOW|RTLD_GLOBAL)) return __LINE__;
        library=browser_library(home,"libnss3.dylib",RTLD_NOW|RTLD_LOCAL);
        if (!library) return __LINE__;
    }
    LOAD(int,NSS_InitReadWrite,(const char *));
    LOAD(int,NSS_Shutdown,(void));
    LOAD(void *,CERT_GetDefaultCertDB,(void));
    LOAD(void *,CERT_FindCertByNickname,(void *,const char *));
    LOAD(int,SEC_DeletePermCertificate,(void *));
    LOAD(void,CERT_DestroyCertificate,(void *));
    LOAD(void *,CERT_NewTempCertificate,(void *,SECItem *,char *,int,int));
    LOAD(int,CERT_ChangeCertTrust,(void *,void *,CERTCertTrust *));
    LOAD(int,CERT_DecodeTrustString,(CERTCertTrust *,const char *));
    LOAD(void *,PK11_GetInternalKeySlot,(void));
    LOAD(int,PK11_NeedUserInit,(void *));
    LOAD(int,PK11_InitPin,(void *,const char *,const char *));
    LOAD(int,PK11_ImportCert,(void *,void *,unsigned long,const char *,int));
    LOAD(void,PK11_FreeSlot,(void *));
    if (NSS_InitReadWrite(directory)!=0) return __LINE__;
    const char *label="WebToApp desktop network session";
    void *db=CERT_GetDefaultCertDB();
    int error=0;
    void *slot=NULL;
    void *certificate=NULL;
    if (!db) {error=__LINE__;goto done;}
    certificate=CERT_FindCertByNickname(db,label);
    if (certificate) {
        if (SEC_DeletePermCertificate(certificate)!=0) {error=__LINE__;goto done;}
        CERT_DestroyCertificate(certificate);
        certificate=NULL;
    }
    if (!bytes) goto done;
    slot=PK11_GetInternalKeySlot();
    if (!slot || (PK11_NeedUserInit(slot) && PK11_InitPin(slot,NULL,"")!=0)) {error=__LINE__;goto done;}
    SECItem der={0,(unsigned char *)bytes,length};
    CERTCertTrust trust={0};
    certificate=CERT_NewTempCertificate(db,&der,NULL,0,1);
    if (!certificate || CERT_DecodeTrustString(&trust,"C,,")!=0) {error=__LINE__;goto done;}
    if (PK11_ImportCert(slot,certificate,0,label,0)!=0) {error=__LINE__;goto done;}
    if (CERT_ChangeCertTrust(db,certificate,&trust)!=0) error=__LINE__;
done:
    if (certificate) CERT_DestroyCertificate(certificate);
    if (slot) PK11_FreeSlot(slot);
    if (NSS_Shutdown()!=0 && !error) error=__LINE__;
    return error;
}
