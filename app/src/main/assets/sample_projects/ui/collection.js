const artwork = (i, product = false) => {
  const [bg, ink, spot] = [
    ['var(--wash)', 'var(--primary)', 'var(--mid)'],
    ['var(--container)', 'var(--on-container)', 'var(--track)'],
    ['var(--inset)', 'var(--strong)', 'var(--card)'],
    ['var(--track)', 'var(--ink)', 'var(--mid)'],
  ][i % 4]
  const object = [
    '<rect x="67" y="25" width="85" height="99" rx="6"/><path stroke="var(--on-primary)" opacity=".5" d="M79 25v99M93 44h40M93 53h25"/><circle cx="112" cy="87" r="15" fill="' +
      spot +
      '"/>',
    '<path d="M74 49h68v31a34 34 0 0 1-68 0Z"/><circle cx="143" cy="70" r="15" stroke="' +
      ink +
      '" fill="none" stroke-width="9"/><ellipse cx="108" cy="49" rx="34" ry="7" fill="var(--ink)"/>',
    '<rect x="72" y="17" width="76" height="113" rx="3"/><rect x="80" y="25" width="60" height="97" fill="' +
      spot +
      '"/><circle cx="108" cy="79" r="26"/>',
    '<path d="M54 97 Q60 117 110 117T166 97Z"/><rect x="82" y="29" width="56" height="73" rx="14"/><rect x="91" y="18" width="38" height="16" rx="6" fill="' +
      spot +
      '"/>',
  ]
  const landscape = [
    '<circle cx="155" cy="53" r="32" fill="' +
      spot +
      '"/><path d="M0 96Q60 45 138 90T220 64V145H0Z" opacity=".55"/><path d="M0 117Q46 145 112 98T220 112V145H0Z"/><path d="M95 90v-30l15-17 15 17v29Z" fill="var(--card)"/><path d="m90 62 20-22 20 22Z"/>',
    '<circle cx="110" cy="75" r="51" fill="' +
      spot +
      '"/><path d="M0 82h220v63H0Z" opacity=".4"/><path d="M0 97h220v48H0Z" opacity=".65"/><path d="M0 129q95-35 220-12v28H0"/><path d="M75 87h63m-46 8h69m-90 9h48" stroke="var(--card)" stroke-width="3"/>',
    '<path d="M0 0h220v145H0Z"/><circle cx="58" cy="43" r="25" fill="' +
      spot +
      '"/><path d="M0 124Q99 86 220 79V145H0Z" fill="var(--mid)"/><path d="M15 21h5m135 19h5m-31-23h4m62 41h6M38 112h58m-67 10h42m-16 9h31" stroke="var(--card)" stroke-width="3"/><path d="M220 44l-67 40-43 17-26 44h136Z" fill="var(--ink)"/>',
    '<path d="M16 145Q5 64 110 10Q215 64 204 145Z" fill="' +
      spot +
      '"/><path d="M44 145Q32 82 110 42Q188 82 176 145Z"/><circle cx="110" cy="100" r="21" fill="var(--card)"/><path d="M110 123v22m-19-8h38" stroke="var(--card)" stroke-width="4"/>',
  ]
  return div(
    'thumb',
    svg(
      '0 0 220 145',
      `<rect width="220" height="145" fill="${bg}"/><g fill="${ink}">${(product ? object : landscape)[i % 4]}</g>`
    )
  )
}
const wpItems = window.samplePosts || []
function gallery(title, kind, seed) {
  const posts = [...seed, ...wpItems]
  let favorites = false
  const search = input(text.search, '', { type: 'search' })
  const screen = stack()
  function open(item, index) {
    modal(item.title, stack(artwork(index), badge(item.tag), el('p', { class: 'entry' }, item.content)))
  }
  function update() {
    const ids = load('bookmarks', [])
    const shown = posts.filter(
      (item) =>
        (!favorites || ids.includes(item.id ?? item.title)) &&
        find(item.title + ' ' + item.content + ' ' + item.tag, search.value)
    )
    const cards = shown.map((item) => {
      const i = posts.indexOf(item)
      const cover = button(artwork(i), () => open(item, i), 'line', { 'aria-label': item.title })
      const line = row(
        sub(item.tag),
        iconBtn(
          'book',
          text.pin,
          () => {
            toggle('bookmarks', item.id ?? item.title)
            update()
          },
          ids.includes(item.id ?? item.title)
        )
      )
      return card(
        cover,
        button(item.title, () => open(item, i), 'flat', {
          style: 'text-align:start;padding:0;font-size:1.03rem',
        }),
        line
      )
    })
    screen.replaceChildren(
      choose([text.all, text.pinned], +favorites, (i) => {
        favorites = !!i
        update()
      }),
      cards.length ? div(kind === 'portfolio' ? 'grid' : 'stack', ...cards) : empty(text.noMatch)
    )
  }
  search.oninput = update
  update()
  render(title, 'WordPress', badge(String(posts.length)), search, screen)
}
