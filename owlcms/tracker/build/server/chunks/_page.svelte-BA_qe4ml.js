import { b as store_get, h as head, u as unsubscribe_stores, j as bind_props } from './index-Cfehssbx.js';
import { X as escape_html, a2 as ssr_context, Y as getContext } from './context-BKgtwneT.js';
import { o as derived, l as writable } from './utils-CfD4IOlG.js';
import './state.svelte-qG0JgCIo.js';
import { l as languageIn } from './url-language-Di9rgs0B.js';

function onDestroy(fn) {
  /** @type {SSRContext} */
  ssr_context.r.on_destroy(fn);
}
const getStores = () => {
  const stores$1 = getContext("__svelte__");
  return {
    /** @type {typeof page} */
    page: {
      subscribe: stores$1.page.subscribe
    },
    /** @type {typeof navigating} */
    navigating: {
      subscribe: stores$1.navigating.subscribe
    },
    /** @type {typeof updated} */
    updated: stores$1.updated
  };
};
const page = {
  subscribe(fn) {
    const store = getStores().page;
    return store.subscribe(fn);
  }
};
function parseTimerMillis(value) {
  if (value === void 0 || value === null || value === "") {
    return null;
  }
  const parsed = parseInt(value, 10);
  return Number.isNaN(parsed) ? null : parsed;
}
function getAthleteWarningThresholds(timerData) {
  const duration = parseTimerMillis(timerData?.duration ?? timerData?.timeAllowed);
  const explicitInitial = parseTimerMillis(timerData?.initialWarningMillis ?? timerData?.athleteInitialWarningMillis);
  const explicitFinal = parseTimerMillis(timerData?.finalWarningMillis ?? timerData?.athleteFinalWarningMillis);
  if (explicitInitial !== null || explicitFinal !== null) {
    return {
      initialWarningMillis: explicitInitial ?? -1,
      finalWarningMillis: explicitFinal ?? -1
    };
  }
  if (duration === 12e4) {
    return { initialWarningMillis: 9e4, finalWarningMillis: 3e4 };
  }
  if (duration === 6e4) {
    return { initialWarningMillis: -1, finalWarningMillis: 3e4 };
  }
  return { initialWarningMillis: -1, finalWarningMillis: -1 };
}
function createTranslationStore() {
  const { subscribe, set, update } = writable({
    en: {}
    // Initialize with empty 'en' locale
  });
  return {
    subscribe,
    setLocale: (locale, translationMap) => {
      update((translations) => ({
        ...translations,
        [locale]: translationMap
      }));
    },
    getTranslation: (key, locale = "en") => {
      let result;
      subscribe((translations) => {
        result = translations[locale]?.[key] || translations.en?.[key] || key;
      })();
      return result;
    }
  };
}
createTranslationStore();
function createCompetitionStore() {
  const state = writable({});
  const status = writable("connecting");
  return {
    subscribe: state.subscribe,
    status: { subscribe: status.subscribe }
  };
}
const competition = createCompetitionStore();
derived(competition, ($c) => $c.athletes ?? []);
derived(competition, ($c) => {
  const timer = $c.timer ?? { state: "stopped" };
  if (timer.timeAllowed && timer.timeRemaining !== void 0) {
    const thresholds = getAthleteWarningThresholds({
      duration: timer.timeAllowed,
      initialWarningMillis: timer.initialWarningMillis,
      finalWarningMillis: timer.finalWarningMillis,
      athleteInitialWarningMillis: timer.athleteInitialWarningMillis,
      athleteFinalWarningMillis: timer.athleteFinalWarningMillis
    });
    return {
      state: timer.timeRemaining > 0 ? "running" : "stopped",
      timeRemaining: timer.timeRemaining,
      startTime: timer.timeRemaining > 0 ? Date.now() - (timer.timeAllowed - timer.timeRemaining) : null,
      duration: timer.timeAllowed,
      initialWarningMillis: thresholds.initialWarningMillis,
      finalWarningMillis: thresholds.finalWarningMillis,
      indefinite: timer.indefinite || false
    };
  }
  return timer;
});
derived(competition, ($c) => {
  const attempt = $c.currentAttempt;
  if (!attempt) return null;
  return {
    athleteName: attempt.athleteName,
    teamName: attempt.teamName,
    startNumber: attempt.startNumber,
    categoryName: attempt.categoryName,
    lift: attempt.attempt === "snatch1" || attempt.attempt === "snatch2" || attempt.attempt === "snatch3" ? "snatch" : "cleanJerk",
    attemptNumber: attempt.attemptNumber,
    weight: attempt.weight
  };
});
derived(competition, ($c) => $c.liftingOrder ?? []);
derived(competition, ($c) => $c.competition ?? {});
derived(competition, ($c) => $c.sessionInfo ?? {});
derived(competition, ($c) => $c.leaders ?? []);
derived(competition, ($c) => $c.displaySettings ?? {});
derived(competition, ($c) => $c.isBreak ?? false);
derived(competition, ($c) => $c.breakType);
derived(competition, ($c) => $c.records);
competition.status;
Math.random().toString(36).substr(2, 9);
function isNoExpiryEnabled(searchParams) {
  if (!searchParams || typeof searchParams.get !== "function") return false;
  const value = searchParams.get("noExpiry");
  return value === "true" || value === "";
}
function _page($$renderer, $$props) {
  $$renderer.component(($$renderer2) => {
    var $$store_subs;
    let language;
    let data = $$props["data"];
    data.config?.category === "documents" || data.config?.customSSE === true;
    function buildApiUrl() {
      const params = new URLSearchParams({ type: data.scoreboardType, lang: language });
      if (data.fopName) {
        params.set("fop", data.fopName);
      }
      for (const [key, value] of Object.entries(data.options || {})) {
        if (key !== "language") params.set(key, String(value));
      }
      return `/api/scoreboard?${params.toString()}`;
    }
    onDestroy(() => {
    });
    language = languageIn(store_get($$store_subs ??= {}, "$page", page).url.searchParams) || data.options?.language || data.config?.options?.find((o) => o.key === "language")?.default || "en";
    isNoExpiryEnabled(store_get($$store_subs ??= {}, "$page", page).url.searchParams);
    buildApiUrl();
    head($$renderer2, ($$renderer3) => {
      $$renderer3.title(($$renderer4) => {
        $$renderer4.push(`<title>${escape_html(data.scoreboardName)} - ${escape_html(data.fopName === "*" ? "All FOPs" : `FOP ${data.fopName}`)}</title>`);
      });
    });
    {
      $$renderer2.push("<!--[!-->");
      $$renderer2.push(`<div class="loading svelte-wm5wpa"><h1 class="svelte-wm5wpa">Loading ${escape_html(data.scoreboardName)}...</h1> <p class="svelte-wm5wpa">${escape_html(data.fopName === "*" ? "All FOPs" : `FOP: ${data.fopName}`)}</p> `);
      {
        $$renderer2.push("<!--[!-->");
      }
      $$renderer2.push(`<!--]--></div>`);
    }
    $$renderer2.push(`<!--]-->`);
    if ($$store_subs) unsubscribe_stores($$store_subs);
    bind_props($$props, { data });
  });
}

export { _page as default };
//# sourceMappingURL=_page.svelte-BA_qe4ml.js.map
