const heading = t('附近长椅', 'Bench finder', 'أقرب مقعد')
const locate = t('定位', 'Locate', 'موقعي')
const view = div('thumb')
view.style.height = '300px'
const results = stack()
const status = sub(
  t(
    '允许定位后，将坐标发送至 OpenStreetMap 和 Overpass 查找附近长椅。',
    'Locate shares your position with OpenStreetMap and Overpass to find benches.',
    'يُرسل تحديد الموقع إحداثياتك إلى OpenStreetMap وOverpass للبحث عن المقاعد.'
  )
)
let map, group, center, controller
const meters = (a, b) => {
  const rad = Math.PI / 180
  return 6371000 * rad * Math.hypot(a[0] - b[0], (a[1] - b[1]) * Math.cos(a[0] * rad))
}
function show(point, benches) {
  center = point
  map.setView(center, 16)
  group.clearLayers()
  L.circleMarker(center, { radius: 9, color: 'var(--ink)' }).addTo(group)
  const sorted = benches
    .map((b) => ({ ...b, distance: Math.round(meters(center, [b.lat, b.lon])) }))
    .sort((a, b) => a.distance - b.distance)
  status.textContent = sorted.length + ' ' + heading + ' · © OpenStreetMap'
  const nodes = sorted.map((b, i) => {
    const marker = L.circleMarker([b.lat, b.lon], { radius: 7, color: 'var(--primary)', fillOpacity: 0.85 }).addTo(
      group
    )
    marker.bindTooltip(String(i + 1))
    const link = el(
      'a',
      {
        href:
          'https://www.openstreetmap.org/directions?engine=fossgis_osrm_foot&route=' +
          encodeURIComponent(center.join(',') + ';' + b.lat + ',' + b.lon),
      },
      t('路线', 'Route', 'المسار')
    )
    return div(
      'line',
      button(
        [div('round', String(i + 1)), b.distance + ' m', sub(b.tags?.material || '')],
        () => {
          map.panTo(marker.getLatLng())
          marker.openTooltip()
          view.scrollIntoView()
        },
        'line grow'
      ),
      link
    )
  })
  results.replaceChildren(nodes.length ? card(list(...nodes)) : empty(text.noMatch))
}
async function locateBenches() {
  if (!map) return
  locateButton.disabled = true
  status.textContent = t('定位中…', 'Locating…', 'جار تحديد الموقع…')
  try {
    const { coords } = await new Promise((resolve, reject) =>
      navigator.geolocation.getCurrentPosition(resolve, reject, { timeout: 12000 })
    )
    const point = [coords.latitude, coords.longitude]
    map.setView(point, 16)
    controller = new AbortController()
    const timeout = setTimeout(() => controller.abort(), 18000)
    try {
      const query =
        '[out:json][timeout:12];node["amenity"="bench"](around:800,' + point.join(',') + ');out 80;'
      const response = await fetch(
        'https://overpass-api.de/api/interpreter?data=' + encodeURIComponent(query),
        { signal: controller.signal }
      )
      if (!response.ok) throw Error()
      show(point, (await response.json()).elements)
    } finally {
      clearTimeout(timeout)
    }
  } catch (err) {
    status.textContent = t(
      '请检查定位授权和网络后重试。',
      'Check location access and your connection.',
      'تحقق من إذن الموقع والاتصال.'
    )
  } finally {
    locateButton.disabled = false
  }
}
const locateButton = button(locate, locateBenches)
locateButton.disabled = true
render(heading, 'Leaflet', locateButton, card(view, status), results)
document.head.append(
  el('link', { rel: 'stylesheet', href: 'https://unpkg.com/leaflet@1.9.4/dist/leaflet.css' })
)
const leaflet = el('script', { src: 'https://unpkg.com/leaflet@1.9.4/dist/leaflet.js' })
leaflet.onload = () => {
  map = L.map(view).setView([30.25, 120.15], 13)
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    attribution: '© OpenStreetMap contributors',
  }).addTo(map)
  group = L.layerGroup().addTo(map)
  locateButton.disabled = false
}
leaflet.onerror = () => {
  view.replaceChildren(
    empty(text.error),
    button(text.refresh, () => location.reload())
  )
}
document.head.append(leaflet)
