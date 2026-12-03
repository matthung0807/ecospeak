<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue';
import AudioPlayer from './AudioPlayer.vue';
import AccountControls from './AccountControls.vue';
import './style.css';

const page = location.pathname.endsWith('/history.html') ? 'history' : location.pathname.endsWith('/dialogue.html') ? 'dialogue' : 'practice';
const scenario = ref(''), quota = ref(null), busy = ref(false), loading = ref(''), error = ref('');
const result = ref(null), items = ref([]), player = ref(null), quotaFailed = ref(false);
const quotaMessage = ref('Loading generation allowance...');
const status = ref(page === 'history' ? 'Loading history...' : 'Loading dialogue...');
const pendingKey = 'ecospeak.pendingGeneration';
function readPending() { try { return JSON.parse(sessionStorage.getItem(pendingKey)); } catch { return null; } }
const pending = ref(readPending());
let resetTimer, historyTimer, stopped = false;
const historyNow = ref(Date.now());
const dayMs = 24 * 60 * 60 * 1000;
function remainingTime(createdTime) {
  const remaining = Date.parse(createdTime) + 7 * dayMs - historyNow.value;
  if (remaining <= 0) return 'Due for deletion';
  if (remaining < dayMs) return 'Less than 1 day remaining';
  const days = Math.ceil(remaining / dayMs);
  return `${days} ${days === 1 ? 'day' : 'days'} remaining`;
}
const canGenerate = computed(() => !busy.value && quota.value?.daily?.remaining > 0 && quota.value?.weekly?.remaining > 0);
const uuid = value => typeof value === 'string' && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value);
const nonblank = value => typeof value === 'string' && value.trim().length > 0;
const object = value => value !== null && typeof value === 'object' && !Array.isArray(value);
const valid = value => object(value) && nonblank(value.topic) && nonblank(value.targetPhrase) && Array.isArray(value.dialogue) && value.dialogue.length > 0 && value.dialogue.every(line => object(line) && nonblank(line.speaker) && nonblank(line.text));
function setPending(value) { pending.value = value; if (value) sessionStorage.setItem(pendingKey, JSON.stringify(value)); else sessionStorage.removeItem(pendingKey); }
function edited() { if (pending.value && pending.value.scenario !== scenario.value.trim()) setPending(null); }
function displayQuota(value) {
  quota.value = value;
  const reservation = value.daily.reserved || value.weekly.reserved ? ` Reservations: ${value.daily.reserved} today, ${value.weekly.reserved} this week.` : '';
  const reset = value.nextAvailableAt ? ` Available again ${new Date(value.nextAvailableAt).toLocaleString(undefined, { timeZone: value.timezone })} (${value.timezone}).` : '';
  quotaMessage.value = `Today: ${value.daily.used} of ${value.daily.limit} used. This week: ${value.weekly.used} of ${value.weekly.limit} used.${reservation}${reset}`;
  quotaFailed.value = false;
  clearTimeout(resetTimer);
  if (value.nextAvailableAt) resetTimer = setTimeout(refreshQuota, Math.min(2147483647, Math.max(1000, new Date(value.nextAvailableAt) - Date.now() + 100)));
}
async function refreshQuota() {
    try { const response = await fetch('/api/dialogs/quota', { cache: 'no-store' }); if (!response.ok) throw new Error('Quota unavailable'); displayQuota(await response.json()); }
    catch { quota.value = null; quotaMessage.value = 'Could not load generation allowance.'; quotaFailed.value = true; }
}
function visible() {
  if (!document.hidden) refreshQuota();
}
async function generate(recovery = null) {
  if (busy.value || (!recovery && !canGenerate.value)) return;
  if (recovery) scenario.value = recovery.scenario;
  const text = scenario.value.trim();
  if (!text) {
    error.value = 'Please enter a scenario.';
    document.getElementById('scenario').focus(); return;
  }
  const request = recovery || (pending.value?.scenario === text ? pending.value : { key: crypto.randomUUID(), scenario: text });
  setPending(request); busy.value = true; error.value = ''; loading.value = 'Generating...';
  try {
    let response;
    while (!stopped) {
      response = await fetch('/api/dialogs/generate', { method: 'POST', headers: { 'Content-Type': 'application/json', 'Idempotency-Key': request.key }, body: JSON.stringify({ scenario: request.scenario }) });
      if (response.status !== 409) break;
      const data = await response.json();
      if (data.code !== 'generation_in_progress') { setPending(null); throw new Error('Generation conflict'); }
      loading.value = 'Generation is still in progress...';
      await new Promise(resolve => setTimeout(resolve, Math.max(1, Number(response.headers.get('Retry-After')) || 1) * 1000));
    }
    if (stopped) return;
    if (response.status === 429) {
      const data = await response.json(); displayQuota(data.quota); setPending(null); error.value = 'Generation allowance exhausted. See reset time above.'; return;
    }
    if (!response.ok) {
      setPending(null); throw new Error('Generation failed');
    }
    const data = await response.json();
    if (!valid(data)) throw new Error('Invalid dialogue response');
    result.value = data; setPending(null);
    await nextTick(); player.value?.set(data.historySaved === true ? data.historyId : null, true);
  } catch (e) {
    console.error(e); error.value = 'Something went wrong. Please try again.';
  }
  finally {
    busy.value = false; loading.value = ''; if (!stopped) await refreshQuota();
  }
}
async function loadHistory() {
  try { const response = await fetch('/api/dialogs/history', { cache: 'no-store' }); if (!response.ok) throw new Error(); const data = await response.json(); if (!Array.isArray(data) || data.length > 10 || !data.every(item => item && uuid(item.id) && nonblank(item.topic) && nonblank(item.createdTime) && Number.isFinite(Date.parse(item.createdTime)))) throw new Error(); items.value = data; status.value = data.length ? '' : 'No dialogue history yet. Generate a dialogue to get started.'; }
  catch { status.value = ''; error.value = 'Could not load history. Please try again.'; }
}
async function loadDialogue() {
  const id = new URLSearchParams(location.search).get('id');
  if (!uuid(id)) { status.value = 'Please select a valid dialogue from History.'; return; }
  try { const response = await fetch('/api/dialogs/history/' + encodeURIComponent(id), { cache: 'no-store' }); if (response.status === 404) { status.value = 'Dialogue not found. It may have expired or the application may have restarted.'; return; } if (!response.ok) throw new Error(); const data = await response.json(); if (!valid(data)) throw new Error(); result.value = data; status.value = ''; await nextTick(); player.value?.set(id, false); }
  catch { status.value = ''; error.value = 'Could not load dialogue. Please try again.'; }
}
onMounted(() => {
  if (page === 'practice') {
    refreshQuota();
    document.addEventListener('visibilitychange', visible);
  } else if (page === 'history') {
    loadHistory();
    historyTimer = setInterval(() => { historyNow.value = Date.now(); }, 60000);
  } else loadDialogue();
});
onBeforeUnmount(() => {
  stopped = true;
  clearTimeout(resetTimer);
  clearInterval(historyTimer);
  document.removeEventListener('visibilitychange', visible);
});
</script>

<template>
  <main class="shell">
    <header><div><a class="brand" href="index.html">EcoSpeak</a><p class="eyebrow">A little practice, every day</p></div><AccountControls /></header>
    <section v-if="page === 'practice'" class="card">
      <h1>Practice natural English</h1><p class="subtitle">Practice natural English in 3 minutes.</p>
      <label for="scenario">Scenario</label><input id="scenario" v-model="scenario" @input="edited" placeholder="Ordering coffee" :aria-invalid="error === 'Please enter a scenario.' ? 'true' : undefined" aria-describedby="error">
      <p class="quota" role="status">{{ quotaMessage }}</p>
      <div class="actions"><button v-if="quotaFailed" @click="refreshQuota">Retry allowance</button><button v-if="pending" :disabled="busy" @click="generate(pending)">Recover pending result</button><button class="primary" :disabled="!canGenerate" @click="generate()">{{ result ? 'Generate Another' : 'Generate Dialogue' }}</button><a class="button" href="history.html">History</a></div>
      <p v-if="loading" role="status">{{ loading }}</p><p id="error" class="error" role="alert">{{ error }}</p>
    </section>
    <section v-else-if="page === 'history'" class="card">
      <nav><a class="button" href="index.html">Go back</a></nav><h1>History</h1><p class="subtitle">Dialogues are due for deletion after 7 days. Only the 10 newest dialogues are kept.</p><p role="status">{{ status }}</p><p class="error" role="alert">{{ error }}</p><ol class="history"><li v-for="item in items" :key="item.id"><a :href="'dialogue.html?id=' + encodeURIComponent(item.id)">{{ item.topic }}</a> <span>— {{ remainingTime(item.createdTime) }}</span></li></ol>
    </section>
    <section v-else class="card"><nav class="actions"><a class="button" href="history.html">Go back</a><a class="button" href="index.html">Home</a></nav><h1>Saved dialogue</h1><p role="status">{{ status }}</p><p class="error" role="alert">{{ error }}</p></section>
    <section v-show="result" class="card result"><h2>{{ result?.topic }}</h2><div class="phrase"><strong>Target Phrase</strong><p>{{ result?.targetPhrase }}</p></div><AudioPlayer ref="player" /><div v-for="(line, index) in result?.dialogue" :key="index" class="dialogue-line"><strong>{{ line.speaker }}:</strong> {{ line.text }}</div></section>
  </main>
</template>
