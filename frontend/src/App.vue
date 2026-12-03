<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick, watch } from 'vue';
import AudioPlayer from './AudioPlayer.vue';
import AccountControls from './AccountControls.vue';
import './style.css';
import { account, authenticated, authLoading, authError, authEpoch, refreshAccount, featureFetch } from './auth';

const page = location.pathname.endsWith('/history.html') ? 'history' : location.pathname.endsWith('/dialogue.html') ? 'dialogue' : 'practice';
const scenario = ref(''), quota = ref(null), busy = ref(false), loading = ref(''), error = ref('');
const result = ref(null), items = ref([]), player = ref(null), quotaFailed = ref(false);
const quotaMessage = ref('Loading generation allowance...');
const status = ref(page === 'history' ? 'Loading history...' : 'Loading dialogue...');
const pendingKey = () => account.value?.user?.id ? `ecospeak.pendingGeneration.${account.value.user.id}` : null;
try { sessionStorage.removeItem('ecospeak.pendingGeneration'); } catch { /* Legacy state is never restored. */ }
function readPending() { try { return JSON.parse(sessionStorage.getItem(pendingKey())); } catch { return null; } }
const pending = ref(null);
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
const canGenerate = computed(() => authenticated.value && !busy.value && quota.value?.daily?.remaining > 0 && quota.value?.weekly?.remaining > 0);
const uuid = value => typeof value === 'string' && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value);
const nonblank = value => typeof value === 'string' && value.trim().length > 0;
const object = value => value !== null && typeof value === 'object' && !Array.isArray(value);
const valid = value => object(value) && nonblank(value.topic) && nonblank(value.targetPhrase) && Array.isArray(value.dialogue) && value.dialogue.length > 0 && value.dialogue.every(line => object(line) && nonblank(line.speaker) && nonblank(line.text));
function setPending(value) {
  pending.value = value;
  const key = pendingKey();
  if (!key) return;
  try { if (value) sessionStorage.setItem(key, JSON.stringify(value)); else sessionStorage.removeItem(key); } catch { /* Recovery remains available in this page. */ }
}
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
    if (!authenticated.value) return;
    const epoch = authEpoch.value;
    try { const response = await featureFetch('/api/dialogs/quota', { cache: 'no-store' }); if (!response.ok) throw new Error('Quota unavailable'); displayQuota(await response.json()); }
    catch { if (epoch !== authEpoch.value || !authenticated.value) return; quota.value = null; quotaMessage.value = 'Could not load generation allowance.'; quotaFailed.value = true; }
}
async function visible() {
  if (document.hidden) return;
  await refreshAccount();
  if (authenticated.value) loadPage();
}
async function generate(recovery = null) {
  const epoch = authEpoch.value;
  if (!authenticated.value || busy.value || (!recovery && !canGenerate.value)) return;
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
    while (!stopped && epoch === authEpoch.value && authenticated.value) {
      response = await featureFetch('/api/dialogs/generate', { method: 'POST', headers: { 'Content-Type': 'application/json', 'Idempotency-Key': request.key }, body: JSON.stringify({ scenario: request.scenario }) });
      if (response.status !== 409) break;
      const data = await response.json();
      if (data.code !== 'generation_in_progress') { setPending(null); throw new Error('Generation conflict'); }
      loading.value = 'Generation is still in progress...';
      await new Promise(resolve => setTimeout(resolve, Math.max(1, Number(response.headers.get('Retry-After')) || 1) * 1000));
    }
    if (stopped || epoch !== authEpoch.value || !authenticated.value) return;
    if (response.status === 429) {
      const data = await response.json(); displayQuota(data.quota); setPending(null); error.value = 'Generation allowance exhausted. See reset time above.'; return;
    }
    if (!response.ok) {
      setPending(null); throw new Error('Generation failed');
    }
    const data = await response.json();
    if (!valid(data)) throw new Error('Invalid dialogue response');
    result.value = data; setPending(null);
    await nextTick(); if (epoch !== authEpoch.value) return; player.value?.set(data.historySaved === true ? data.historyId : null, true);
  } catch (e) {
    if (epoch !== authEpoch.value || !authenticated.value) return;
    console.error(e); error.value = 'Something went wrong. Please try again.';
  }
  finally {
    if (epoch === authEpoch.value && authenticated.value) { busy.value = false; loading.value = ''; if (!stopped) await refreshQuota(); }
  }
}
async function loadHistory() {
  const epoch = authEpoch.value;
  try { const response = await featureFetch('/api/dialogs/history', { cache: 'no-store' }); if (!response.ok) throw new Error(); const data = await response.json(); if (!Array.isArray(data) || data.length > 10 || !data.every(item => item && uuid(item.id) && nonblank(item.topic) && nonblank(item.createdTime) && Number.isFinite(Date.parse(item.createdTime)))) throw new Error(); items.value = data; status.value = data.length ? '' : 'No dialogue history yet. Generate a dialogue to get started.'; }
  catch { if (epoch !== authEpoch.value || !authenticated.value) return; status.value = ''; error.value = 'Could not load history. Please try again.'; }
}
async function loadDialogue() {
  const epoch = authEpoch.value;
  const id = new URLSearchParams(location.search).get('id');
  if (!uuid(id)) { status.value = 'Please select a valid dialogue from History.'; return; }
  try { const response = await featureFetch('/api/dialogs/history/' + encodeURIComponent(id), { cache: 'no-store' }); if (response.status === 404) { status.value = 'Dialogue not found. It may have expired or the application may have restarted.'; return; } if (!response.ok) throw new Error(); const data = await response.json(); if (!valid(data)) throw new Error(); result.value = data; status.value = ''; await nextTick(); if (epoch !== authEpoch.value) return; player.value?.set(id, false); }
  catch { if (epoch !== authEpoch.value || !authenticated.value) return; status.value = ''; error.value = 'Could not load dialogue. Please try again.'; }
}
function loadPage() {
  if (page === 'practice') refreshQuota();
  else if (page === 'history') loadHistory();
  else loadDialogue();
}
let priorOwner = null;
watch(authEpoch, () => {
  if (priorOwner) {
    try { sessionStorage.removeItem(`ecospeak.pendingGeneration.${priorOwner}`); } catch { /* Optional storage. */ }
  }
  player.value?.clear();
  clearTimeout(resetTimer);
  scenario.value = ''; quota.value = null; result.value = null; items.value = [];
  pending.value = null; busy.value = false; loading.value = ''; error.value = '';
  quotaFailed.value = false; quotaMessage.value = 'Loading generation allowance...';
  status.value = page === 'history' ? 'Loading history...' : 'Loading dialogue...';
}, { flush: 'sync' });
watch(() => account.value?.user?.id, id => {
  priorOwner = id || null;
  if (!authenticated.value) return;
  const restored = readPending();
  pending.value = restored && typeof restored.key === 'string' && nonblank(restored.scenario) ? restored : null;
  loadPage();
}, { flush: 'sync' });
onMounted(() => {
  refreshAccount();
  document.addEventListener('visibilitychange', visible);
  window.addEventListener('focus', visible);
  historyTimer = setInterval(() => { historyNow.value = Date.now(); }, 60000);
});
onBeforeUnmount(() => {
  stopped = true;
  clearTimeout(resetTimer);
  clearInterval(historyTimer);
  document.removeEventListener('visibilitychange', visible);
  window.removeEventListener('focus', visible);
});
</script>

<template>
  <main class="shell">
    <header><div><a class="brand" href="index.html">EcoSpeak</a><p class="eyebrow">A little practice, every day</p></div><AccountControls /></header>
    <section v-if="!authenticated" class="card">
      <h1>Welcome to EcoSpeak</h1>
      <p v-if="authLoading" role="status">Checking your account…</p>
      <template v-else-if="authError"><p class="error" role="alert">{{ authError }}</p><button @click="refreshAccount">Retry account status</button></template>
      <p v-else-if="account && !account.enabled">Google sign-in is unavailable. Please try again when sign-in is configured.</p>
      <p v-else>Sign in with Google to generate dialogues and access your private history and audio.</p>
    </section>
    <section v-else-if="page === 'practice'" class="card">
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
    <section v-if="authenticated && result" class="card result"><h2>{{ result?.topic }}</h2><div class="phrase"><strong>Target Phrase</strong><p>{{ result?.targetPhrase }}</p></div><AudioPlayer ref="player" /><div v-for="(line, index) in result?.dialogue" :key="index" class="dialogue-line"><strong>{{ line.speaker }}:</strong> {{ line.text }}</div></section>
  </main>
</template>
