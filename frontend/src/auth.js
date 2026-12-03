import { ref, computed } from 'vue';

export const account = ref(null);
export const authLoading = ref(true);
export const authError = ref('');
export const authEpoch = ref(0);
export const authenticated = computed(() => account.value?.enabled === true && account.value?.authenticated === true);
let refreshNumber = 0;
let channel;
try { channel = new BroadcastChannel('ecospeak.session'); } catch { /* Storage events remain available. */ }

function apply(state) {
  if (account.value?.user?.id !== state?.user?.id || authenticated.value !== (state?.enabled && state?.authenticated)) {
    authEpoch.value++;
  }
  account.value = state;
}
export function lockSession() {
  ++refreshNumber;
  authEpoch.value++;
  account.value = null;
  authLoading.value = false;
}
export async function refreshAccount() {
  const current = ++refreshNumber;
  authLoading.value = true;
  try {
    const response = await fetch('/api/auth/me', { cache: 'no-store', credentials: 'same-origin' });
    if (!response.ok) throw new Error();
    const state = await response.json();
    if (typeof state.enabled !== 'boolean' || typeof state.authenticated !== 'boolean'
        || (state.authenticated && (!state.user?.id || !state.user?.displayName))) throw new Error();
    if (current !== refreshNumber) return;
    const previousOwner = account.value?.user?.id;
    apply(state);
    if (previousOwner !== state.user?.id) announce();
    authError.value = '';
  } catch {
    if (current !== refreshNumber) return;
    apply(null);
    authError.value = 'Could not load account status. Please retry.';
  } finally {
    if (current === refreshNumber) authLoading.value = false;
  }
}
function assertCurrent(epoch) {
  if (!authenticated.value || epoch !== authEpoch.value) throw new Error('Session changed');
}
export async function featureFetch(url, options = {}) {
  const epoch = authEpoch.value;
  const owner = account.value?.user?.id;
  assertCurrent(epoch);
  const headers = new Headers(options.headers);
  if (!['GET', 'HEAD', 'OPTIONS'].includes((options.method || 'GET').toUpperCase())) {
    const response = await fetch('/api/auth/csrf', { cache: 'no-store', credentials: 'same-origin' });
    if (!response.ok) throw new Error('Could not load security token');
    const csrf = await response.json();
    assertCurrent(epoch);
    if (!csrf.headerName || !csrf.token) throw new Error('Invalid security token');
    headers.set(csrf.headerName, csrf.token);
  }
  const response = await fetch(url, { ...options, headers, cache: 'no-store', credentials: 'same-origin' });
  assertCurrent(epoch);
  if (response.status === 401) {
    lockSession();
    announce();
    throw new Error('Sign in required');
  }
  if (response.headers.get('X-EcoSpeak-Account') !== owner) {
    lockSession();
    refreshAccount();
    throw new Error('Account changed');
  }
  const parse = response.json.bind(response);
  response.json = async () => {
    const data = await parse();
    assertCurrent(epoch);
    return data;
  };
  return response;
}
function announce() {
  channel?.postMessage({ owner: account.value?.user?.id || null });
  try { localStorage.setItem('ecospeak.sessionChanged', JSON.stringify({ owner: account.value?.user?.id || null, nonce: crypto.randomUUID() })); } catch { /* Optional cross-tab fallback. */ }
}
export async function signOutAccount() {
  const response = await fetch('/api/auth/csrf', { cache: 'no-store', credentials: 'same-origin' });
  if (!response.ok) throw new Error();
  const csrf = await response.json();
  if (!csrf.headerName || !csrf.token) throw new Error();
  const logout = await fetch('/api/auth/logout', {
    method: 'POST', credentials: 'same-origin', headers: { [csrf.headerName]: csrf.token }
  });
  if (logout.status !== 204) throw new Error();
  lockSession();
  announce();
  await refreshAccount();
}
function sessionChanged(message) {
  if ((account.value?.user?.id || null) === message?.owner) return;
  lockSession();
  refreshAccount();
}
if (channel) channel.onmessage = event => sessionChanged(event.data);
window.addEventListener('storage', event => {
  if (event.key === 'ecospeak.sessionChanged') {
    try { sessionChanged(JSON.parse(event.newValue)); } catch { /* Ignore invalid notifications. */ }
  }
});
