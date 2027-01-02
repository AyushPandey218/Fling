const test = require('node:test')
const assert = require('node:assert/strict')
const Ajv = require('ajv')
const schema = require('../schemas/pairing-v1.json')
const { messages, invalid, traces } = require('../test-fixtures/pairing-v1.json')

const valid = new Ajv().compile(schema)
const { start, reply, yes, stop } = messages

// Test oracle only. The transport supplies the sender and elapsed time.
function evaluate(events) {
  let state = 'idle'
  let session
  const votes = new Set()
  for (const [sender, msg, elapsedMs = 0] of events) {
    if (!['A', 'B'].includes(sender) || !valid(msg)) return 'rejected'
    if (state === 'idle') {
      if (msg.type !== 'request' || sender !== 'A') return 'rejected'
      session = msg.session
      state = 'requested'
      continue
    }
    if (msg.session !== session || !['requested', 'waiting'].includes(state)) return 'rejected'
    if (elapsedMs >= 60000) return 'expired'
    if (msg.type === 'cancel') {
      state = 'cancelled'
    } else if (state === 'requested' && msg.type === 'accept' && sender === 'B') {
      state = 'waiting'
    } else if (state === 'waiting' && msg.type === 'confirm' && !votes.has(sender)) {
      votes.add(sender)
      if (votes.size === 2) state = 'confirmed'
    } else {
      return 'rejected'
    }
  }
  return state
}

test('portable examples match the schema', () => {
  for (const msg of Object.values(messages)) assert.ok(valid(msg))
  for (const msg of invalid) assert.equal(valid(msg), false)
})

test('reject missing, misplaced and unrecognized fields', () => {
  for (const msg of Object.values(messages)) {
    for (const key of Object.keys(msg)) {
      const partial = { ...msg }
      delete partial[key]
      assert.equal(valid(partial), false)
    }
    for (const [key, value] of Object.entries({ ...start, ...stop, extra: true })) {
      if (!(key in msg)) assert.equal(valid({ ...msg, [key]: value }), false)
    }
  }
  for (const patch of [{ method: 'relay' }, { platform: 'web' }, { v: '1' },
    { type: 'trust' }, { session: 'F'.repeat(32) }, { session: start.session + '\n' }]) {
    assert.equal(valid({ ...start, ...patch }), false)
  }
  assert.equal(valid({ ...stop, reason: 'unknown' }), false)
})

test('bound display names by Unicode code points', () => {
  assert.ok(valid({ ...start, name: '🌊'.repeat(48) }))
  for (const name of ['', ' River', 'River ', 'x\n', 'x\u0000y', 'a\u202eb', '🌊'.repeat(49)]) {
    assert.equal(valid({ ...start, name }), false)
  }
})

for (const { steps, result } of traces) {
  test(steps.join(' ') + ' -> ' + result, () => {
    const events = steps.map(step => {
      const [sender, key] = step.split(':')
      assert.ok(Object.hasOwn(messages, key))
      return [sender, messages[key]]
    })
    assert.equal(evaluate(events), result)
  })
}

test('supported directions and entry points', () => {
  for (const method of ['qr', 'nearby', 'manual']) {
    for (const [from, to] of [['android', 'windows'], ['windows', 'android'], ['android', 'android']]) {
      assert.equal(evaluate([
        ['A', { ...start, method, platform: from }], ['B', { ...reply, platform: to }],
        ['B', yes], ['A', yes]
      ]), 'confirmed')
    }
  }
})

test('deadline, wrong session and late messages', () => {
  const prefix = [['A', start], ['B', reply], ['A', yes]]
  assert.equal(evaluate([...prefix, ['B', yes, 59999]]), 'confirmed')
  assert.equal(evaluate([...prefix, ['B', yes, 60000]]), 'expired')
  assert.equal(evaluate([...prefix, ['B', { ...yes, session: 'a'.repeat(32) }]]), 'rejected')
  assert.equal(evaluate([...prefix, ['B', yes], ['A', start]]), 'rejected')
  assert.equal(evaluate([...prefix, ['C', yes]]), 'rejected')
})
