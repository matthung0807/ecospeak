<script setup>
import { ref, computed, watch } from 'vue';
import { account, authLoading as loading, authError, refreshAccount as refresh, signOutAccount } from './auth';

const signingOut = ref(false);
const error = ref('');
const pictureFailed = ref(false);
const signInFailed = ref(new URLSearchParams(location.search).has('authError'));
watch(() => account.value?.user?.pictureUrl, () => { pictureFailed.value = false; });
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
async function signOut() {
    signingOut.value = true;
    error.value = '';
    try {
        await signOutAccount();
        signInFailed.value = false;
    } catch {
        error.value = 'Could not sign out. Please retry.';
    } finally {
        signingOut.value = false;
    }
}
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
        <div v-if="error || authError" class="account-error">
            <p class="error" role="alert">{{ error || authError }}</p>
            <button v-if="!signingOut" @click="refresh">Retry account status</button>
        </div>
    </div>
</template>
