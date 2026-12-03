<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue';

const account = ref(null);
const loading = ref(true);
const signingOut = ref(false);
const error = ref('');
const pictureFailed = ref(false);
const signInFailed = ref(new URLSearchParams(location.search).has('authError'));
const registrationFull = new URLSearchParams(location.search).get('authError') === 'registration_full';
const picture = computed(() => {
    const url = account.value?.user?.pictureUrl;
    if (!url || pictureFailed.value) return null;
    try {
        return new URL(url).protocol === 'https:' ? url : null;
    } catch {
        return null;
    }
});
let requestNumber = 0;
let disposed = false;
async function refresh() {
    const current = ++requestNumber;
    loading.value = true;
    try {
        const response = await fetch('/api/auth/me', { cache: 'no-store' });
        if (!response.ok) throw new Error();
        const state = await response.json();
        if (typeof state.enabled !== 'boolean' || typeof state.authenticated !== 'boolean'
                || (state.authenticated && (!state.user?.id || !state.user?.displayName))) throw new Error();
        if (disposed || current !== requestNumber) return;
        if (account.value?.user?.pictureUrl !== state.user?.pictureUrl) pictureFailed.value = false;
        account.value = state;
        error.value = '';
    } catch {
        if (!disposed && current === requestNumber) error.value = 'Could not load account status. Please retry.';
    } finally {
        if (!disposed && current === requestNumber) loading.value = false;
    }
}
async function signOut() {
    signingOut.value = true;
    error.value = '';
    ++requestNumber;
    try {
        const response = await fetch('/api/auth/csrf', { cache: 'no-store' });
        if (!response.ok) throw new Error();
        const csrf = await response.json();
        if (!csrf.headerName || !csrf.token) throw new Error();
        const logout = await fetch('/api/auth/logout', {
            method: 'POST', headers: { [csrf.headerName]: csrf.token }
        });
        if (logout.status !== 204) throw new Error();
        signInFailed.value = false;
        await refresh();
    } catch {
        error.value = 'Could not sign out. Please retry.';
    } finally {
        signingOut.value = false;
    }
}
function focused() {
    if (!signingOut.value) refresh();
}
onMounted(() => {
    refresh();
    window.addEventListener('focus', focused);
});
onBeforeUnmount(() => {
    disposed = true;
    ++requestNumber;
    window.removeEventListener('focus', focused);
});
</script>

<template>
    <div class="account" aria-label="Account" :aria-busy="loading || signingOut">
        <p v-if="signInFailed" class="error" role="alert">{{ registrationFull
            ? 'Registration is full. EcoSpeak supports a maximum of 10 registered users. Existing users can still sign in.'
            : 'Google sign-in did not complete. Please try again.' }}</p>
        <p v-if="loading && !account" role="status">Loading account…</p>
        <template v-if="account">
            <p v-if="!account.enabled" class="account-note">Google sign-in is unavailable.</p>
            <div v-else-if="account.authenticated" class="account-person">
                <img v-if="picture" :src="picture" alt="" width="36" height="36"
                    referrerpolicy="no-referrer" @error="pictureFailed = true">
                <span v-else class="account-avatar" aria-hidden="true">{{ account.user.displayName.slice(0, 1) }}</span>
                <span class="account-name">{{ account.user.displayName }}</span>
                <button :disabled="signingOut" @click="signOut">{{ signingOut ? 'Signing out…' : 'Sign out' }}</button>
            </div>
            <a v-else class="button" href="/oauth2/authorization/google">Sign in with Google</a>
        </template>
        <div v-if="error" class="account-error">
            <p class="error" role="alert">{{ error }}</p>
            <button v-if="!signingOut" @click="refresh">Retry account status</button>
        </div>
    </div>
</template>
