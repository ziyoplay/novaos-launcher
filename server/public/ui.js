document.addEventListener('click', event => {
  const button = event.target.closest('button')
  if (!button) return
  if (button.dataset.open) document.getElementById(button.dataset.open).showModal()
  if (button.hasAttribute('data-close')) button.closest('dialog').close()
  if (button.dataset.confirm && !confirm(button.dataset.confirm)) event.preventDefault()
  if (button.hasAttribute('data-eye')) {
    const field = button.parentElement.querySelector('input')
    field.type = field.type === 'password' ? 'text' : 'password'
    button.setAttribute('aria-pressed', String(field.type === 'text'))
  }
})

const toast = document.querySelector('.toast')
if (toast) {
  setTimeout(() => toast.remove(), 3500)
  history.replaceState(null, '', location.pathname + location.hash)
}

const grid = document.getElementById('rooms')
if (grid) {
  const tabs = [...document.querySelectorAll('[data-filter]')]
  const search = document.querySelector('.search input')
  let filter = 'all'
  function refresh() {
    const cards = [...grid.querySelectorAll('.room')]
    const match = (card, key) => key === 'all' || card.dataset.flags.split(' ').includes(key)
    for (const tab of tabs) {
      tab.setAttribute('aria-pressed',String(tab.dataset.filter === filter))
      tab.querySelector('small').textContent = cards.filter(c => match(c,tab.dataset.filter)).length
    }
    for (const card of cards)
      card.hidden = !match(card, filter) || !card.dataset.terms.toLowerCase().includes(search.value.trim().toLowerCase())
    document.getElementById('empty').hidden = cards.some(c => !c.hidden)
  }
  search.addEventListener('input',refresh)
  for (const tab of tabs) tab.addEventListener('click',() => {
    filter = tab.dataset.filter
    refresh()
  })
  refresh()

  // An unanswered order rings on every refresh until somebody answers it. Browsers allow sound only after a click.
  const audio = new AudioContext()
  const showMute = () => { document.getElementById('mute').hidden = audio.state === 'running' }
  audio.onstatechange = showMute
  for (const type of ['click','keydown']) document.addEventListener(type,() => audio.resume())
  function ring() {
    if (audio.state !== 'running' || !document.getElementById('late').childElementCount) return
    for (const [i,pitch] of [880,660,880,660].entries()) {
      const tone = audio.createOscillator(), volume = audio.createGain(), at = audio.currentTime + i*0.25
      tone.frequency.value = pitch
      volume.gain.setValueAtTime(0.4,at)
      volume.gain.linearRampToValueAtTime(0,at+0.23)
      tone.connect(volume).connect(audio.destination)
      tone.start(at)
      tone.stop(at+0.24)
    }
  }
  audio.resume().then(ring)
  setTimeout(showMute,500)

  // A hidden tab or an open form must not silence the alarm, so it polls too.
  // Keep open forms and their original room version intact while staff are editing.
  async function poll() {
    try {
      const result = await fetch('/', {signal:AbortSignal.timeout(10000)})
      if (result.redirected) {
        if (!document.querySelector('dialog[open]')) location.replace('/login')
        return
      }
      if (!result.ok) throw Error()
      const page = new DOMParser().parseFromString(await result.text(),'text/html')
      const incoming = page.getElementById('rooms')
      if (!incoming) return
      document.getElementById('late').replaceChildren(...page.getElementById('late').childNodes)
      ring()
      if (document.querySelector('dialog[open]')) return
      for (const el of grid.querySelectorAll('details[open]')) {
        const card = incoming.querySelector('#'+CSS.escape(el.closest('.room').id))
        const next = card?.querySelector('details.'+el.className)
        if (next) next.open=true
      }
      const active = document.activeElement
      grid.replaceChildren(...incoming.children)
      if (active.dataset?.open) grid.querySelector('[data-open="'+active.dataset.open+'"]')?.focus({preventScroll:true})
      document.getElementById('stale').hidden = true
      refresh()
    } catch {
      document.getElementById('stale').hidden = false
    }
  }
  setInterval(poll,30000)
}
