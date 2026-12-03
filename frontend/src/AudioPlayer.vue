<script setup>
import { ref, onBeforeUnmount } from 'vue';
import { featureFetch, authenticated, refreshAccount } from './auth';
const speed = ref('1'), label = ref('Play'), disabled = ref(true), retry = ref(false), message = ref('');
let generation = 0, current = null, media = null, timer = null, controller = null;
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
function stop() {
  generation++; clearTimeout(timer); controller?.abort(); controller = null;
  if (media) { media.pause(); media.removeAttribute('src'); media.load(); media = null; }
  label.value = 'Play'; disabled.value = true; retry.value = false;
}
function unavailable(token, expired = false) {
  if (token !== generation) return;
  disabled.value = true; retry.value = !expired && !!current;
  message.value = expired ? 'Audio is unavailable because this dialogue has expired from history.' : 'Audio could not be prepared. Select Retry audio to try again.';
}
function ready(token, url) {
  if (token !== generation) return;
  if (url !== `/api/dialogs/history/${current}/audio`) throw new Error('Invalid audio URL');
  const audio = new Audio(); audio.preload = 'none'; audio.playbackRate = Number(speed.value); audio.src = url; media = audio;
  audio.addEventListener('play', () => { if (token === generation && media === audio) label.value = 'Pause'; });
  audio.addEventListener('pause', () => { if (token === generation && media === audio) label.value = 'Play'; });
  audio.addEventListener('ended', () => { if (token === generation && media === audio) { label.value = 'Play'; message.value = 'Audio finished. Select Play to replay.'; } });
  audio.addEventListener('error', () => { if (token === generation && media === audio) { label.value = 'Play'; message.value = 'Audio could not be played. Select Play to retry playback.'; } });
  disabled.value = false; retry.value = false; message.value = 'Audio ready.';
}
async function request(token, prepare) {
  if (token !== generation || !current) return;
  const active = new AbortController(); controller = active;
  const timeout = setTimeout(() => active.abort(), 15000);
  const base = `/api/dialogs/history/${current}/audio`;
  try {
    const response = await featureFetch(prepare ? base : base + '/status', { method: prepare ? 'POST' : 'GET', cache: 'no-store', signal: active.signal });
    if (token !== generation) return;
    if (response.status === 404) { unavailable(token, true); return; }
    if (!response.ok) throw new Error('Audio request failed');
    const data = await response.json();
    if (token !== generation) return;
    if (data.status === 'ready') ready(token, data.audioUrl);
    else if (data.status === 'generating') { disabled.value = true; retry.value = false; message.value = 'Generating audio…'; timer = setTimeout(() => request(token, false), 1000); }
    else if (data.status === 'not_generated' || data.status === 'failed') { unavailable(token); if (data.status === 'not_generated') message.value = 'Audio is not available yet. Select Retry audio to prepare it.'; }
    else throw new Error('Invalid audio status');
  } catch { if (token === generation) unavailable(token); }
  finally { clearTimeout(timeout); }
}
async function play() {
  await refreshAccount();
  if (!authenticated.value || disabled.value || !media) return;
  const token = generation, audio = media;
  if (!audio.paused) { audio.pause(); return; }
  if (audio.ended) audio.currentTime = 0;
  if (audio.error) audio.load();
  try { await audio.play(); if (token !== generation || media !== audio) audio.pause(); }
  catch { if (token === generation) message.value = 'Audio could not be played. Select Play to try again.'; }
}
function prepare() { if (!current) return; stop(); message.value = 'Generating audio…'; request(generation, true); }
function set(id, prepareNow) {
  stop(); current = typeof id === 'string' && uuid.test(id) ? id.toLowerCase() : null;
  if (!current) { message.value = 'Audio requires a dialogue saved to history.'; return; }
  message.value = prepareNow ? 'Generating audio…' : 'Checking audio…'; request(generation, prepareNow);
}
function changeSpeed() { if (media) media.playbackRate = Number(speed.value); }
window.addEventListener('pagehide', stop);
onBeforeUnmount(() => { window.removeEventListener('pagehide', stop); stop(); });
function clear() { stop(); current = null; message.value = ''; }
defineExpose({ set, clear });
</script>

<template>
  <div class="audio-controls" aria-label="Dialogue audio">
    <button :disabled="disabled" @click="play">{{ label }}</button>
    <label for="audioSpeed">Speed</label><select id="audioSpeed" v-model="speed" @change="changeSpeed">
      <option value="0.75">0.75x</option>
      <option value="1">1x</option>
      <option value="1.25">1.25x</option>
      <option value="1.5">1.5x</option>
    </select>
    <button v-if="retry" @click="prepare">Retry audio</button><span>AI-generated voices</span>
    <p class="audio-status" role="status" aria-live="polite">{{ message }}</p>
  </div>
</template>
