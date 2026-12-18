const name = t('相机库存', 'Camera stock', 'مخزون الكاميرات')
const units = t('库存', 'Stock', 'الكمية')
const field = input(text.search, '', { type: 'search' })
const view = stack()
let mode = 0
start(async () => {
  const items = (await api('/api/items')).data
  const display = () => {
    const data = items.filter((i) => find(i.name, field.value) && (mode !== 1 || i.stock > 0))
    if (mode === 2) data.sort((a, b) => a.price - b.price)
    const stock = list(
      ...data.map((item) =>
        button(
          [
            div('grow', h(item.name), sub('US$ ' + item.price)),
            badge(units + ' ' + item.stock),
            icon('next'),
          ],
          async () => {
            const path = '/api/items/' + item.id
            const response = await api(path)
            const box = modal(
              item.name,
              stack(
                sub('GET ' + path),
                el('pre', {}, JSON.stringify(response, null, 2)),
                action(load('pins', []).includes(item.id) ? text.remove : text.pin, () => {
                  toggle('pins', item.id)
                  display()
                  box.close()
                })
              )
            )
          },
          'line'
        )
      )
    )
    if (!data.length) stock.append(empty(text.noMatch))
    view.replaceChildren(
      choose([text.all, t('有货', 'In stock', 'متوفر'), t('低价优先', 'Price ↑', 'الأرخص')], mode, (i) => {
        mode = i
        display()
      }),
      card(stock),
      ...items
        .filter((i) => load('pins', []).includes(i.id))
        .map((i) =>
          row(
            h(i.name),
            iconBtn(
              'star',
              text.pinned,
              () => {
                toggle('pins', i.id)
                display()
              },
              true
            )
          )
        )
    )
  }
  field.oninput = display
  display()
  render(
    name,
    'Go · Gin',
    badge('REST'),
    div(
      'grid',
      stat(
        units,
        items.reduce((sum, i) => sum + i.stock, 0)
      ),
      stat(t('型号', 'Models', 'الطرز'), items.length)
    ),
    field,
    view
  )
})
