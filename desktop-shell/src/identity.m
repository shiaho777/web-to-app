#import <Foundation/Foundation.h>
#import <Security/Security.h>
#import <SecurityInterface/SFChooseIdentityPanel.h>

static NSArray *identities(void) {
    NSArray *stores=@[
        @{(__bridge id)kSecUseDataProtectionKeychain:@YES,
          (__bridge id)kSecAttrAccessGroup:(__bridge id)kSecAttrAccessGroupToken},
        @{},
        @{(__bridge id)kSecUseDataProtectionKeychain:@YES}
    ];
    NSMutableArray *items=[NSMutableArray array];
    NSMutableSet *seen=[NSMutableSet set];
    BOOL readable=NO;
    for (NSDictionary *attributes in stores) {
        NSMutableDictionary *query=attributes.mutableCopy;
        query[(__bridge id)kSecClass]=(__bridge id)kSecClassIdentity;
        query[(__bridge id)kSecReturnRef]=@YES;
        query[(__bridge id)kSecMatchLimit]=(__bridge id)kSecMatchLimitAll;
        CFTypeRef result=NULL;
        OSStatus status=SecItemCopyMatching((__bridge CFDictionaryRef)query,&result);
        if (status==errSecItemNotFound) readable=YES;
        if (status!=errSecSuccess) continue;
        readable=YES;
        NSArray *matches=CFBridgingRelease(result);
        for (id match in matches) {
            SecCertificateRef cert=NULL;
            if (SecIdentityCopyCertificate((__bridge SecIdentityRef)match,&cert)!=errSecSuccess) continue;
            NSData *der=CFBridgingRelease(SecCertificateCopyData(cert));
            CFRelease(cert);
            if (!der || [seen containsObject:der]) continue;
            [seen addObject:der];
            [items addObject:match];
        }
    }
    return readable ? items : nil;
}

static NSArray *chainForCertificate(SecCertificateRef certificate) {
    NSMutableArray *chain=[NSMutableArray array];
    NSData *leaf=CFBridgingRelease(SecCertificateCopyData(certificate));
    [chain addObject:[leaf base64EncodedStringWithOptions:0]];
    SecPolicyRef policy=SecPolicyCreateBasicX509();
    SecTrustRef trust=NULL;
    if (SecTrustCreateWithCertificates(certificate,policy,&trust)==errSecSuccess) {
        SecTrustSetNetworkFetchAllowed(trust,false);
        BOOL trusted=SecTrustEvaluateWithError(trust,NULL);
        NSArray *certificates=nil;
        if (@available(macOS 12.0,*)) {
            certificates=CFBridgingRelease(SecTrustCopyCertificateChain(trust));
        } else {
            NSMutableArray *legacy=[NSMutableArray array];
            for (CFIndex i=0;i<SecTrustGetCertificateCount(trust);i++) {
                [legacy addObject:(__bridge id)SecTrustGetCertificateAtIndex(trust,i)];
            }
            certificates=legacy;
        }
        for (NSUInteger i=1;i<certificates.count && i<16;i++) {
            SecCertificateRef cert=(__bridge SecCertificateRef)certificates[i];
            if (trusted && i+1==certificates.count) {
                NSData *subject=CFBridgingRelease(SecCertificateCopyNormalizedSubjectSequence(cert));
                NSData *issuer=CFBridgingRelease(SecCertificateCopyNormalizedIssuerSequence(cert));
                if ([subject isEqual:issuer]) break;
            }
            NSData *der=CFBridgingRelease(SecCertificateCopyData(cert));
            [chain addObject:[der base64EncodedStringWithOptions:0]];
        }
        CFRelease(trust);
    }
    CFRelease(policy);
    return chain;
}

char *wta_identities(void) {
    @autoreleasepool {
        NSArray *available=identities();
        if (!available) return NULL;
        NSMutableArray *chains=[NSMutableArray array];
        for (id item in available) {
            SecCertificateRef cert=NULL;
            if (SecIdentityCopyCertificate((__bridge SecIdentityRef)item,&cert)!=errSecSuccess) continue;
            [chains addObject:chainForCertificate(cert)];
            CFRelease(cert);
        }
        NSData *json=[NSJSONSerialization dataWithJSONObject:chains options:0 error:NULL];
        return json ? strndup(json.bytes,json.length) : NULL;
    }
}

void wta_identities_free(char *json){free(json);}

void *wta_identity_open(const unsigned char *der,size_t len) {
    @autoreleasepool {
        NSData *selected=[NSData dataWithBytes:der length:len];
        for (id item in identities()) {
            SecIdentityRef identity=(__bridge SecIdentityRef)item;
            SecCertificateRef certificate=NULL;
            if (SecIdentityCopyCertificate(identity,&certificate)!=errSecSuccess) continue;
            NSData *leaf=CFBridgingRelease(SecCertificateCopyData(certificate));
            CFRelease(certificate);
            if (![leaf isEqual:selected]) continue;
            SecKeyRef key=NULL;
            if (SecIdentityCopyPrivateKey(identity,&key)==errSecSuccess) return (void *)key;
        }
        return NULL;
    }
}

void wta_identity_close(void *key){CFRelease(key);}

static SecKeyAlgorithm algorithm(uint16_t scheme) {
    switch (scheme) {
        case 0x0804:return kSecKeyAlgorithmRSASignatureMessagePSSSHA256;
        case 0x0805:return kSecKeyAlgorithmRSASignatureMessagePSSSHA384;
        case 0x0806:return kSecKeyAlgorithmRSASignatureMessagePSSSHA512;
        case 0x0401:return kSecKeyAlgorithmRSASignatureMessagePKCS1v15SHA256;
        case 0x0501:return kSecKeyAlgorithmRSASignatureMessagePKCS1v15SHA384;
        case 0x0601:return kSecKeyAlgorithmRSASignatureMessagePKCS1v15SHA512;
        case 0x0403:return kSecKeyAlgorithmECDSASignatureMessageX962SHA256;
        case 0x0503:return kSecKeyAlgorithmECDSASignatureMessageX962SHA384;
        case 0x0603:return kSecKeyAlgorithmECDSASignatureMessageX962SHA512;
        default:return NULL;
    }
}

bool wta_identity_supports(void *key,uint16_t scheme) {
    SecKeyAlgorithm alg=algorithm(scheme);
    return alg && SecKeyIsAlgorithmSupported(key,kSecKeyOperationTypeSign,alg);
}

size_t wta_identity_sign(void *key,uint16_t scheme,const unsigned char *message,size_t len,unsigned char *out,size_t capacity) {
    @autoreleasepool {
        SecKeyAlgorithm alg=algorithm(scheme);
        if (!alg) return 0;
        NSData *bytes=[NSData dataWithBytes:message length:len];
        NSData *signature=CFBridgingRelease(SecKeyCreateSignature(key,alg,(__bridge CFDataRef)bytes,NULL));
        if (!signature.length || signature.length>capacity) return 0;
        [signature getBytes:out length:signature.length];
        return signature.length;
    }
}

NSURLCredential *wta_keychain_credential(NSURLProtectionSpace *space) {
    NSMutableArray *options=[NSMutableArray array];
    for (id item in identities()) {
        SecCertificateRef leaf=NULL;
        if (SecIdentityCopyCertificate((__bridge SecIdentityRef)item,&leaf)!=errSecSuccess) continue;
        NSArray *chain=chainForCertificate(leaf);
        CFRelease(leaf);
        BOOL matches=!space.distinguishedNames.count;
        for (NSString *encoded in chain) {
            if (matches) break;
            NSData *der=[[NSData alloc] initWithBase64EncodedString:encoded options:0];
            SecCertificateRef certificate=SecCertificateCreateWithData(NULL,(__bridge CFDataRef)der);
            if (!certificate) continue;
            NSData *issuer=CFBridgingRelease(SecCertificateCopyNormalizedIssuerSequence(certificate));
            matches=issuer && [space.distinguishedNames containsObject:issuer];
            CFRelease(certificate);
        }
        if (matches) [options addObject:item];
    }
    if (!options.count) return nil;
    SFChooseIdentityPanel *panel=[SFChooseIdentityPanel sharedChooseIdentityPanel];
    NSString *site=[NSString stringWithFormat:@"https://%@:%ld",space.host,(long)space.port];
    if ([panel runModalForIdentities:options message:site]!=NSModalResponseOK) return nil;
    SecIdentityRef selected=panel.identity;
    if (!selected || ![options containsObject:(__bridge id)selected]) return nil;
    return [NSURLCredential credentialWithIdentity:selected certificates:nil persistence:NSURLCredentialPersistenceNone];
}
