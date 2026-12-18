const cities = [
  ['杭州', 'Hangzhou', 'هانغتشو', 24, 16, 0, 68, 9],
  ['上海', 'Shanghai', 'شنغهاي', 21, 15, 1, 76, 13],
  ['北京', 'Beijing', 'بكين', 19, 8, 0, 36, 18],
  ['深圳', 'Shenzhen', 'شنتشن', 28, 23, 2, 88, 10],
  ['东京', 'Tokyo', 'طوكيو', 22, 14, 1, 63, 11],
  ['纽约', 'New York', 'نيويورك', 17, 9, 0, 51, 15],
  ['伦敦', 'London', 'لندن', 15, 10, 2, 83, 12],
  ['迪拜', 'Dubai', 'دبي', 34, 26, 0, 39, 17],
  ['巴黎', 'Paris', 'باريس', 18, 12, 1, 68, 14],
  ['开罗', 'Cairo', 'القاهرة', 31, 22, 0, 32, 8],
]
const conditions = [t('晴', 'Sunny', 'مشمس'), t('多云', 'Cloudy', 'غائم'), t('阵雨', 'Showers', 'زخات')]
const nameOf = (c) => t(...c.slice(0, 3))
let city = load('city', 0),
  fahrenheit = load('fahrenheit', false),
  day = 0
const degree = (n) => (fahrenheit ? Math.round(n * 1.8 + 32) : n) + '°'
function sky(kind) {
  const palette = [
    ['#f6ce84', '#99b7a1', '#4c7965', '#345b4d'],
    ['#f3ddae', '#acb8b4', '#748887', '#49605d'],
    ['#c6d1cb', '#95aeb5', '#647f90', '#415764'],
  ][kind]
  const [sun, hills, pines, land] = palette
  const trees = Array.from({ length: 36 }, (_, i) => {
    const x = 255 + i * 8,
      y = 145 - 43 * Math.sin(i / 23) - i * 0.64
    return (
      '<path transform="translate(' +
      x +
      ' ' +
      y +
      ') scale(' +
      (1 + Math.sin(i * 7) * 0.48) +
      ')" d="M-5 0 0-18 5 0Z"/>'
    )
  }).join('')
  return svg(
    '0 0 400 168',
    `
    <circle cx="308" cy="58" r="42" fill="${sun}"/>
    <g fill="#fff" opacity=".8"><path d="M169 70h93q-8-13-25-9-16-32-36-3-24-4-32 12Z"/>
    ${kind ? '<path d="M267 45h130q-9-17-32-13-19-37-47-8-29-11-51 21Z"/>' : ''}</g>
    <path d="M0 116Q55 80 122 113T270 94T400 77V168H0Z" fill="${hills}"/>
    <path d="M0 100Q75 118 158 128L294 146 0 168Z" fill="${pines}"/>
    <path d="M0 132Q95 111 400 140V168H0Z" fill="#e2ece5"/>
    <g stroke="#98b4ac" stroke-width="1.6"><path d="M70 132h63m-17 7h112m-176 9h107m41 8h55"/></g>
    <g fill="${land}">${trees}<path d="M200 168Q250 116 400 95V168Z"/><path d="M0 134Q71 143 100 168H0Z"/></g>
    <g transform="translate(225 121)"><path fill="#f9f2d7" d="M0 0 11 10h-22Z"/><path fill="#b75b38" d="M-15 12H13L8 16H-9Z"/></g>
    ${kind === 2 ? '<path stroke="#7394a1" stroke-width="2" d="M263 60l-4 9m24-8-4 9m33-15-4 9m30-6-4 9m21-8-4 9"/>' : ''}
  `
  )
}
function locations() {
  const q = input(t('输入城市名称', 'Find a city', 'ابحث عن مدينة'), '', { type: 'search' })
  const results = list()
  const box = modal(t('选择城市', 'Choose city', 'اختر المدينة'), stack(q, results))
  function update() {
    const entries = cities.map((c, i) => [c, i]).filter(([c]) => find(c.slice(0, 3).join(' '), q.value))
    entries.sort(
      (a, b) => Number(load('favorites', []).includes(b[1])) - Number(load('favorites', []).includes(a[1]))
    )
    results.replaceChildren(
      ...entries.map(([c, i]) =>
        row(
          button(
            row(nameOf(c), sub(degree(c[3]))),
            () => {
              save('city', i)
              city = i
              day = 0
              box.close()
              paint()
            },
            'line grow'
          ),
          iconBtn(
            'star',
            text.pin,
            () => {
              toggle('favorites', i)
              update()
            },
            load('favorites', []).includes(i)
          )
        )
      )
    )
    if (!entries.length) results.append(empty(text.noMatch))
  }
  q.oninput = update
  update()
}
function paint() {
  const c = cities[city]
  const days = Array.from({ length: 7 }, (_, i) => {
    const date = new Date()
    date.setDate(date.getDate() + i)
    return {
      label: i ? date.toLocaleDateString(locale, { weekday: 'short' }) : t('今天', 'Today', 'اليوم'),
      kind: (c[5] + [0, 1, 1, 2, 1, 0, 0][i]) % 3,
      hi: c[3] + [0, 2, 1, -2, -1, 1, 3][i],
      lo: c[4] + [0, 1, 0, -2, -2, 0, 1][i],
    }
  })
  const d = days[day],
    temp = d.hi - 2
  const banner = div(
    'card weather',
    div('summary', row(badge(d.label), sub(text.sample)), big(degree(temp)), h(conditions[d.kind])),
    sky(d.kind),
    div(
      'details row',
      ...[
        [t('最高 / 最低', 'High / Low', 'أعلى / أدنى'), degree(d.hi) + ' / ' + degree(d.lo)],
        [t('湿度', 'Humidity', 'الرطوبة'), Math.min(99, c[6] + day) + '%'],
        [t('风速', 'Wind', 'الرياح'), c[7] + day + ' km/h'],
      ].map(([label, n]) => div('', sub(label), el('strong', { dir: 'ltr' }, n)))
    )
  )
  const hours = [6, 9, 12, 15, 18, 21].map((hour, i) => [
    hour,
    [d.lo, temp - 3, temp, d.hi, temp - 2, d.lo + 2][i],
  ])
  const chart = svg(
    '0 0 320 87',
    '<path d="M15 44H305" stroke="#dbded3" stroke-dasharray="3 3"/><polyline points="' +
      hours.map(([hr, n], i) => [22 + i * 55, 25 + (d.hi - n) * 2.8].join(',')).join(' ') +
      '" fill="none" stroke="#527861" stroke-width="2.3"/>' +
      hours
        .map(
          ([hr, n], i) =>
            `<g transform="translate(${22 + i * 55} 0)" text-anchor="middle" font-size="12" fill="#424438"><circle cy="${25 + (d.hi - n) * 2.8}" r="3.6" fill="#527861"/><text y="${15 + (d.hi - n) * 2.8}">${degree(n)}</text><text y="81">${String(hr).padStart(2, '0')}:00</text></g>`
        )
        .join('')
  )
  const forecast = days.map((item, i) =>
    button(
      [
        div('grow', item.label),
        sub(conditions[item.kind]),
        el('b', { dir: 'ltr' }, degree(item.hi) + ' / ' + degree(item.lo)),
        icon(i === day ? 'check' : 'next'),
      ],
      () => {
        day = i
        paint()
        window.scrollTo(0, 0)
      },
      'line',
      { 'aria-pressed': String(i === day) }
    )
  )
  render(
    nameOf(c),
    t('天气', 'Weather', 'الطقس'),
    div(
      'tools',
      button(
        fahrenheit ? '°F' : '°C',
        () => {
          save('fahrenheit', !fahrenheit)
          fahrenheit = !fahrenheit
          paint()
        },
        'soft'
      ),
      button(t('城市', 'Cities', 'المدن'), locations)
    ),
    banner,
    card(h(t('分时气温', 'Hourly temperature', 'الحرارة خلال اليوم')), chart),
    card(h(t('七日预报', 'Seven days', 'سبعة أيام')), list(...forecast))
  )
}
paint()
