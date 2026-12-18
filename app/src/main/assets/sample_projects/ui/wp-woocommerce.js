const products = [
  [t('布面手账', 'Cloth journal', 'دفتر قماشي'), 18],
  [t('陶瓷杯', 'Stoneware cup', 'كوب خزفي'), 24],
  [t('装饰画', 'Art print', 'لوحة فنية'), 32],
  [t('随行瓶', 'Flask', 'قارورة'), 28],
]
const cartTitle = t('购物车', 'Basket', 'السلة')
let quantities = load(
  'basket',
  products.map(() => 0)
)
const count = () => quantities.reduce((a, b) => a + b, 0)
const amount = () => quantities.reduce((sum, q, i) => sum + q * products[i][1], 0)
function change(i, step) {
  const next = quantities.slice()
  next[i] = Math.max(0, Math.min(99, next[i] + step))
  save('basket', next)
  quantities = next
  shop()
}
function basket() {
  const body = stack()
  const box = modal(cartTitle, body)
  function update() {
    const rows = products.flatMap(([name, price], i) =>
      quantities[i]
        ? [
            div(
              'line',
              div('grow', h(name), sub('$' + price * quantities[i])),
              iconBtn('minus', '−', () => {
                change(i, -1)
                update()
              }),
              quantities[i],
              iconBtn('plus', text.add, () => {
                change(i, 1)
                update()
              })
            ),
          ]
        : []
    )
    body.replaceChildren(
      ...(rows.length
        ? [
            ...rows,
            row(text.sample, h('US$ ' + amount())),
            button(t('模拟结算', 'Demo checkout', 'دفع تجريبي'), () => {
              const total = amount()
              quantities = products.map(() => 0)
              save('basket', quantities)
              shop()
              body.replaceChildren(
                h('US$ ' + total),
                sub(
                  t(
                    '模拟订单已完成，未扣款。',
                    'Demo order complete. No payment taken.',
                    'اكتمل الطلب التجريبي دون دفع.'
                  )
                )
              )
            }),
          ]
        : [empty()])
    )
  }
  update()
}
function shop() {
  render(
    t('日用小店', 'Everyday goods', 'متجر يومي'),
    'WordPress · ' + text.sample,
    button(cartTitle + ' · ' + count(), basket),
    div(
      'grid',
      ...products.map(([name, price], i) =>
        div(
          'panel',
          artwork(i, true),
          h(name),
          sub('US$ ' + price),
          button(text.add + (quantities[i] ? ' · ' + quantities[i] : ''), () => change(i, 1), 'soft')
        )
      )
    )
  )
}
shop()
