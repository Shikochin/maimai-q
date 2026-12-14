// Whether the console is in its wide layout (B2, B3): from 900 px the four tabs are on the left,
// machine cards side by side and sheets are dialogs.
import { ref } from 'vue'

const query = typeof window !== 'undefined' && window.matchMedia ? window.matchMedia('(min-width: 900px)') : null
export const isWide = ref(Boolean(query?.matches))
query?.addEventListener?.('change', (event) => { isWide.value = event.matches })
