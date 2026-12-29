const strings = {
    zh: ['允许网站通知', '取消网站通知', '此操作对当前浏览器中的整个网站生效。点击通知将在浏览器中打开链接。', '已订阅，可以关闭此页。', '已取消订阅，可以关闭此页。', '无法确认。请检查浏览器的网站权限及系统通知设置，或返回应用使用后台接收。'],
    en: ['Allow site notifications', 'Unsubscribe', 'This affects the entire site in this browser. Clicking a notification opens its link here.', 'Subscribed. You can close this page.', 'Unsubscribed. You can close this page.', 'Could not confirm. Check site permissions and system notifications or use the app’s background receiver.'],
    ar: ['السماح بإشعارات الموقع', 'إلغاء الاشتراك', 'يسري على الموقع بأكمله في هذا المتصفح. تفتح الروابط هنا.', 'تم الاشتراك. يمكنك إغلاق الصفحة.', 'تم إلغاء الاشتراك. يمكنك إغلاق الصفحة.', 'تعذر التأكيد. راجع أذونات الموقع والنظام أو استخدم الاستقبال في الخلفية.'],
    pt: ['Permitir notificações', 'Cancelar inscrição', 'Vale para todo o site neste navegador. Os links serão abertos aqui.', 'Inscrição feita. Pode fechar a página.', 'Inscrição cancelada. Pode fechar a página.', 'Falha na confirmação. Verifique as permissões ou use a recepção em segundo plano do app.'],
    es: ['Permitir notificaciones', 'Cancelar suscripción', 'Se aplica a todo el sitio en este navegador. Los enlaces se abrirán aquí.', 'Suscripción activa. Puedes cerrar la página.', 'Suscripción cancelada. Puedes cerrar la página.', 'No se pudo confirmar. Revisa los permisos o usa la recepción en segundo plano de la aplicación.'],
    fr: ['Autoriser les notifications', 'Se désabonner', 'Concerne tout le site dans ce navigateur. Les liens s’ouvrent ici.', 'Abonnement confirmé. Vous pouvez fermer cette page.', 'Abonnement annulé. Vous pouvez fermer cette page.', 'Échec de la confirmation. Vérifiez les autorisations ou utilisez la réception en arrière-plan.'],
    de: ['Mitteilungen erlauben', 'Abo beenden', 'Gilt für die gesamte Website in diesem Browser. Links öffnen sich hier.', 'Abo bestätigt. Sie können die Seite schließen.', 'Abo beendet. Sie können die Seite schließen.', 'Bestätigung fehlgeschlagen. Berechtigungen prüfen oder Hintergrundempfang in der App verwenden.'],
    ru: ['Разрешить уведомления', 'Отписаться', 'Действует для всего сайта в этом браузере. Ссылки открываются здесь.', 'Подписка оформлена. Можно закрыть страницу.', 'Подписка отменена. Можно закрыть страницу.', 'Не удалось подтвердить. Проверьте разрешения или включите фоновый приём в приложении.'],
    ja: ['通知を許可', '購読を解除', 'このブラウザのサイト全体に適用されます。リンクはここで開きます。', '購読しました。ページを閉じてください。', '解除しました。ページを閉じてください。', '確認できません。権限を確認するかアプリのバックグラウンド受信をお使いください。'],
    ko: ['알림 허용', '구독 해지', '이 브라우저의 사이트 전체에 적용됩니다. 링크는 여기에서 열립니다.', '구독했습니다. 페이지를 닫아도 됩니다.', '구독을 해지했습니다. 페이지를 닫아도 됩니다.', '확인할 수 없습니다. 권한을 확인하거나 앱의 백그라운드 수신을 사용하세요.']
}
const lang = navigator.language.split('-')[0]
const labels = strings[lang] || strings.en
document.documentElement.lang = labels === strings.en ? 'en' : lang
document.documentElement.dir = lang === 'ar' ? 'rtl' : 'ltr'
const params = new URLSearchParams(location.hash.slice(1))
const ticket = params.get('ticket')
const action = params.get('action')
const browser = params.get('browser')
history.replaceState(null, '', location.pathname)
const enable = action === 'subscribe'
const button = document.querySelector('button')
const statusText = document.querySelector('p')
document.querySelector('h1').textContent = location.host
button.textContent = labels[enable ? 0 : 1]
document.title = button.textContent + ' · ' + location.host

async function send(name, details) {
    const response = await fetch(name, {
        method: 'POST', redirect: 'error', credentials: 'omit',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ticket, action, browser, ...details })
    })
    if (response.status !== 204) throw new Error()
}

async function prepare() {
    if (!ticket || !/^[\w-]{43}$/.test(ticket) || !['subscribe','unsubscribe'].includes(action) ||
        !['Safari','Edge'].includes(browser)) throw new Error()
    if (browser === 'Edge' ? !/\bEdg\//.test(navigator.userAgent) :
        !/Apple Computer/.test(navigator.vendor) || !/Version\/.*Safari\//.test(navigator.userAgent)) throw new Error()
    const config = await fetch('config.json', { redirect:'error',credentials:'omit' }).then(r => r.json())
    const bytes = atob(config.vapid.replace(/-/g,'+').replace(/_/g,'/') + '=')
    const applicationServerKey = Uint8Array.from(bytes, c => c.charCodeAt(0))
    const ready = await navigator.serviceWorker.register('worker.js', { scope:'./' })
    const worker = ready.active || ready.waiting || ready.installing
    if (!worker || !ready.pushManager) throw new Error()
    if (worker.state !== 'activated') {
        await new Promise((resolve, reject) => {
            const timer = setTimeout(reject, 15000)
            const observe = () => {
                if (!['activated','redundant'].includes(worker.state)) return
                clearTimeout(timer)
                worker.removeEventListener('statechange', observe)
                if (worker.state === 'activated') resolve()
                else reject()
            }
            worker.addEventListener('statechange', observe)
            observe()
        })
    }
    const previous = await ready.pushManager.getSubscription()
    button.hidden = false
    statusText.textContent = labels[2]
    button.onclick = async () => {
        button.disabled = true
        try {
            if (enable) {
                const sub = await ready.pushManager.subscribe({ userVisibleOnly:true, applicationServerKey })
                const url = new URL(sub.endpoint)
                if (url.protocol !== 'https:' || !url.hostname.endsWith(browser === 'Edge' ? '.notify.windows.com' : '.push.apple.com')) {
                    if (!previous) await sub.unsubscribe()
                    throw new Error()
                }
                await send(action, { subscription:sub.toJSON() })
            } else {
                if (previous && !(await previous.unsubscribe())) throw new Error()
                await send(action, { endpoint:previous?.endpoint })
            }
            statusText.textContent = labels[enable ? 3 : 4]
            button.hidden = true
        } catch {
            await failed()
        }
    }
}

async function failed() {
    button.hidden = true
    statusText.textContent = labels[5]
    if (ticket && /^[\w-]{43}$/.test(ticket)) await send('cancel', {}).catch(() => {})
}

prepare().catch(failed)
