const heading = t('地图链接生成器', 'Map link builder', 'منشئ روابط الخرائط')
const latitude = t('纬度', 'Latitude', 'خط العرض')
const longitude = t('经度', 'Longitude', 'خط الطول')
const zoom = t('缩放', 'Zoom', 'التكبير')
const lat = input(latitude, '', { type: 'number', min: -90, max: 90, step: 'any' })
const lon = input(longitude, '', { type: 'number', min: -180, max: 180, step: 'any' })
const scale = input(zoom, 15, { type: 'range', min: 1, max: 19 })
const panel = stack()
function update() {
  panel.replaceChildren()
  if (!lat.value || !lon.value || !lat.validity.valid || !lon.validity.valid) {
    panel.append(sub(t('纬度范围 ±90，经度范围 ±180。', 'Latitude ±90, longitude ±180.', 'خط العرض ±90 وخط الطول ±180.')))
    return
  }
  const x = Number(lat.value), y = Number(lon.value), z = Number(scale.value)
  const url = 'https://www.openstreetmap.org/?mlat=' + x + '&mlon=' + y + '#map=' + z + '/' + x + '/' + y
  const geo = 'geo:' + x + ',' + y + '?z=' + z
  const anchor = el('a', { href: url }, 'OpenStreetMap')
  panel.append(...[[geo, 'Android'], [url, 'Web'], [anchor.outerHTML, 'HTML']].map(([value, type]) =>
    card(row(h(type), action(copyLabel, () => copyText(value))), el('code', { dir: 'ltr' }, value))))
  panel.append(anchor)
}
lat.oninput = lon.oninput = scale.oninput = update
render(heading, 'WebToApp · Android', null,
  card(div('grid', field(latitude, lat), field(longitude, lon)), field(zoom, scale)), panel)
update()
