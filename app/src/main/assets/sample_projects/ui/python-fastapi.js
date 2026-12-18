const search = input(text.search, '', { type: 'search' })
const shelf = div('grid')
const author = t('作者', 'Author', 'المؤلف')
const heading = t('小书店', 'Bookshop', 'متجر الكتب')
const total = sub('')
let books = []
function compose() {
  const fields = [
    input(text.title),
    input(author),
    input('USD', '', { type: 'number', step: '.01', min: 0, max: 99999 }),
  ]
  fields.forEach((f) => (f.required = true))
  modal(text.add, stack(...fields), async () => {
    await api('/api/books', 'POST', {
      title: fields[0].value,
      author: fields[1].value,
      price: +fields[2].value,
    })
    search.value = ''
    await refresh()
  })
}
async function inspect(id) {
  const item = await api('/api/books/' + id)
  const box = modal(
    item.title,
    stack(
      h(item.author),
      sub('US$ ' + item.price.toFixed(2)),
      button(
        text.remove,
        () =>
          confirmRemove(item.title, async () => {
            await api('/api/books/' + id, 'DELETE')
            box.close()
            await refresh()
          }),
        'danger'
      )
    )
  )
}
function paint() {
  const shown = books.filter((b) => find(b.title + ' ' + b.author, search.value))
  total.textContent = shown.length + ' / ' + books.length
  shelf.replaceChildren(
    ...shown.map((item) => {
      const art = div(
        'thumb',
        svg(
          '0 0 150 105',
          `<rect width="150" height="105" fill="${['#e3d9ca', '#d4e6d8', '#e6dfb9'][item.id % 3]}"/><g transform="translate(47 9) rotate(-8 28 43)"><rect x="3" y="4" width="60" height="85" fill="#21241525" rx="5"/><rect width="60" height="85" rx="4" fill="${['#823f2c', '#355848', '#43445a'][item.id % 3]}"/><path stroke="#ffffff70" d="M6 0v85M15 17h36m-36 6h19"/><circle cx="32" cy="55" r="15" fill="#f1ce89"/></g>`
        )
      )
      return button(
        [art, h(item.title), sub(item.author), badge('US$ ' + item.price.toFixed(2))],
        () => inspect(item.id),
        'panel',
        { style: 'color:inherit;text-align:start;align-content:start' }
      )
    })
  )
  if (!shown.length) shelf.append(empty(books.length ? text.noMatch : text.empty))
}
async function refresh() {
  books = await api('/api/books')
  paint()
}
search.oninput = paint
start(async () => {
  await refresh()
  render(
    heading,
    'FastAPI',
    button(text.add, compose),
    search,
    row(total, el('a', { href: '/openapi.json' }, 'OpenAPI')),
    shelf
  )
})
