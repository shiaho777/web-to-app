#import <WebKit/WebKit.h>
#import <Security/Security.h>
#import <Network/Network.h>
#import <objc/runtime.h>

extern bool wta_session_certificate(const char *name,const unsigned char *der,size_t len);

@interface WTAGestureConfiguration : WKWebViewConfiguration
@end

@implementation WTAGestureConfiguration
- (void)setMediaTypesRequiringUserActionForPlayback:(WKAudiovisualMediaTypes)types {
    [super setMediaTypesRequiringUserActionForPlayback:WKAudiovisualMediaTypeAll];
}
@end

void *wta_gesture_configuration(bool ephemeral) {
    WKWebViewConfiguration *config = [WTAGestureConfiguration new];
    if (ephemeral) config.websiteDataStore = [WKWebsiteDataStore nonPersistentDataStore];
    config.mediaTypesRequiringUserActionForPlayback = WKAudiovisualMediaTypeAll;
    return (__bridge_retained void *)config;
}

bool wta_public_proxy(void) {
    if (@available(macOS 14.0, *)) {
        return [WKWebsiteDataStore instancesRespondToSelector:@selector(setProxyConfigurations:)];
    }
    return false;
}

extern NSURLCredential *wta_keychain_credential(NSURLProtectionSpace *);

@interface WTADelegate : NSObject <WKNavigationDelegate,WKUIDelegate>
@property(nonatomic,strong) id original;
@property(nonatomic,copy) NSArray *anchors;
@property(nonatomic,copy) NSString *origin;
@property(nonatomic) unsigned flags;
@end

@implementation WTADelegate
- (BOOL)respondsToSelector:(SEL)selector {
    return [super respondsToSelector:selector] || [_original respondsToSelector:selector];
}
- (id)forwardingTargetForSelector:(SEL)selector {
    return [_original respondsToSelector:selector] ? _original : [super forwardingTargetForSelector:selector];
}
- (void)webView:(WKWebView *)webView requestMediaCapturePermissionForOrigin:(WKSecurityOrigin *)origin
 initiatedByFrame:(WKFrameInfo *)frame type:(WKMediaCaptureType)type
 decisionHandler:(void (^)(WKPermissionDecision))reply API_AVAILABLE(macos(12.0)) {
    NSURLComponents *source = [NSURLComponents new];
    source.scheme = origin.protocol;
    source.host = origin.host;
    if (origin.port > 0) source.port = @(origin.port);
    NSURLComponents *allowed = [NSURLComponents componentsWithString:_origin];
    BOOL (^matches)(NSURLComponents *) = ^BOOL(NSURLComponents *url) {
        if (![url.scheme isEqual:allowed.scheme] || ![url.host isEqual:allowed.host]) return NO;
        NSInteger fallback = [url.scheme isEqual:@"https"] ? 443 : 80;
        return (url.port ? url.port.integerValue : fallback) == (allowed.port ? allowed.port.integerValue : fallback);
    };
    BOOL camera = type == WKMediaCaptureTypeCamera || type == WKMediaCaptureTypeCameraAndMicrophone;
    BOOL microphone = type == WKMediaCaptureTypeMicrophone || type == WKMediaCaptureTypeCameraAndMicrophone;
    BOOL enabled = (camera || microphone) && (!camera || (_flags & 2)) && (!microphone || (_flags & 4));
    BOOL trusted = !(_flags & 8) && matches(source) && matches([NSURLComponents componentsWithURL:webView.URL resolvingAgainstBaseURL:NO]);
    reply(enabled && trusted ? WKPermissionDecisionPrompt : WKPermissionDecisionDeny);
}
- (void)webView:(WKWebView *)view didReceiveAuthenticationChallenge:(NSURLAuthenticationChallenge *)challenge
 completionHandler:(void (^)(NSURLSessionAuthChallengeDisposition,NSURLCredential *))reply {
    NSURLProtectionSpace *space = challenge.protectionSpace;
    if ((_flags & 16) && [space.authenticationMethod isEqual:NSURLAuthenticationMethodClientCertificate]) {
        NSURLCredential *credential=challenge.previousFailureCount ? nil : wta_keychain_credential(space);
        if (credential) reply(NSURLSessionAuthChallengeUseCredential,credential);
        else reply(NSURLSessionAuthChallengeRejectProtectionSpace,nil);
        return;
    }
    if ([space.authenticationMethod isEqual:NSURLAuthenticationMethodServerTrust] && space.serverTrust && space.host.length && !challenge.previousFailureCount) {
        NSArray *chain = nil;
        SecCertificateRef leaf = NULL;
        if (@available(macOS 12.0, *)) {
            chain = CFBridgingRelease(SecTrustCopyCertificateChain(space.serverTrust));
            leaf = (__bridge SecCertificateRef)chain.firstObject;
        } else {
            leaf = SecTrustGetCertificateAtIndex(space.serverTrust,0);
        }
        NSData *der = leaf ? CFBridgingRelease(SecCertificateCopyData(leaf)) : nil;
        if (der && wta_session_certificate(space.host.UTF8String,der.bytes,der.length)) {
            reply(NSURLSessionAuthChallengeUseCredential,[NSURLCredential credentialForTrust:space.serverTrust]);
            return;
        }
    }
    if (![space.authenticationMethod isEqual:NSURLAuthenticationMethodServerTrust] || _anchors.count == 0) {
        if ([_original respondsToSelector:_cmd]) [_original webView:view didReceiveAuthenticationChallenge:challenge completionHandler:reply];
        else reply(NSURLSessionAuthChallengePerformDefaultHandling,nil);
        return;
    }
    SecTrustRef trust = space.serverTrust;
    SecPolicyRef policy = SecPolicyCreateSSL(true,(__bridge CFStringRef)space.host);
    BOOL valid = trust && policy && space.host.length && !challenge.previousFailureCount &&
        SecTrustSetPolicies(trust,policy) == errSecSuccess &&
        SecTrustSetAnchorCertificates(trust,(__bridge CFArrayRef)_anchors) == errSecSuccess &&
        SecTrustSetAnchorCertificatesOnly(trust,(_flags & 1) == 0) == errSecSuccess &&
        SecTrustEvaluateWithError(trust,NULL);
    if (policy) CFRelease(policy);
    if (valid) reply(NSURLSessionAuthChallengeUseCredential,[NSURLCredential credentialForTrust:trust]);
    else reply(NSURLSessionAuthChallengeCancelAuthenticationChallenge,nil);
}
@end

bool wta_bind_policy(void *pointer,const unsigned char *bytes,size_t length,const char *origin,unsigned flags,uint16_t port) {
    WKWebView *view = (__bridge WKWebView *)pointer;
    NSData *data = [NSData dataWithBytes:bytes length:length];
    NSArray *list = [NSJSONSerialization JSONObjectWithData:data options:0 error:NULL];
    if (![list isKindOfClass:NSArray.class]) return false;
    NSMutableArray *anchors = [NSMutableArray array];
    for (NSString *value in list) {
        NSData *der = [[NSData alloc] initWithBase64EncodedString:value options:0];
        if (!der) return false;
        SecCertificateRef certificate = SecCertificateCreateWithData(NULL,(__bridge CFDataRef)der);
        if (!certificate) return false;
        [anchors addObject:CFBridgingRelease(certificate)];
    }
    WTADelegate *navigation = [WTADelegate new];
    WTADelegate *ui = [WTADelegate new];
    navigation.original = view.navigationDelegate;
    ui.original = view.UIDelegate;
    navigation.anchors = anchors;
    ui.anchors = anchors;
    ui.origin = [NSString stringWithUTF8String:origin];
    navigation.origin = ui.origin;
    navigation.flags = ui.flags = flags;
    if (@available(macOS 14.0,*)) {
        if (port && !(flags&8)) {
            nw_endpoint_t endpoint=nw_endpoint_create_host("127.0.0.1",@(port).stringValue.UTF8String);
            if (!endpoint) return false;
            nw_proxy_config_t proxy=nw_proxy_config_create_http_connect(endpoint,NULL);
            if (!proxy) return false;
            view.configuration.websiteDataStore.proxyConfigurations=@[proxy];
        }
    } else if (port) return false;
    static char retention;
    objc_setAssociatedObject(view,&retention,@[navigation,ui],OBJC_ASSOCIATION_RETAIN_NONATOMIC);
    view.navigationDelegate = navigation;
    view.UIDelegate = ui;
    return true;
}

char *wta_download_panel(const char *name) {
    @autoreleasepool {
        NSSavePanel *panel;
        if (name) {
            panel = [NSSavePanel savePanel];
            panel.nameFieldStringValue = [NSString stringWithUTF8String:name];
        } else {
            NSOpenPanel *open = [NSOpenPanel openPanel];
            open.canChooseFiles = NO;
            open.canChooseDirectories = YES;
            open.allowsMultipleSelection = NO;
            panel = open;
        }
        panel.canCreateDirectories = YES;
        if ([panel runModal] != NSModalResponseOK || !panel.URL.isFileURL) return NULL;
        return strdup(panel.URL.fileSystemRepresentation);
    }
}
