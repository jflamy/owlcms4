import { h as head, a as attr, b as store_get, c as ensure_array_like, d as attr_class, f as attr_style, g as stringify, u as unsubscribe_stores, j as bind_props } from './index-Cfehssbx.js';
import { l as writable } from './utils-CfD4IOlG.js';
import './state.svelte-qG0JgCIo.js';
import { X as escape_html } from './context-BKgtwneT.js';

function html(value) {
  var html2 = String(value ?? "");
  var open = "<!---->";
  return open + html2 + "<!---->";
}
const colorScheme = writable("dark");
function instancesOf(scoreboards, card) {
  return scoreboards.filter((scoreboard) => scoreboard.instanceOf === card.type).sort((a, b) => a.instanceName.localeCompare(b.instanceName, void 0, { numeric: true }));
}
function chosenInstance(scoreboards, card, chosen) {
  const instances = instancesOf(scoreboards, card);
  return instances.find((instance) => instance.type === chosen[card.type]) || instances[0] || null;
}
function hasUnsavedChanges(options, values = {}, saved = {}) {
  return options.some(({ key }) => (values[key] ?? "") !== (saved[key] ?? ""));
}
function isSent(option, value) {
  if (value === void 0 || value === null) return false;
  return value !== "" || Boolean(option && option.type !== "number");
}
function _page($$renderer, $$props) {
  $$renderer.component(($$renderer2) => {
    var $$store_subs;
    let configuredCategoryOrder, visibleScoreboards, scoreboardsByCategory, categorySections, categoryOrder, pageTitle, versionInfo, versionLabel, versionTitle;
    let data = $$props["data"];
    let scoreboardOptions = {};
    let showModal = false;
    let modalScoreboard = null;
    let modalFop = null;
    let chosenInstances = {};
    let toasts = [];
    let expandedCategory = null;
    function sortScoreboards(a, b) {
      return (a.order || 999) - (b.order || 999);
    }
    function getCategoryIndex(category) {
      return configuredCategoryOrder.findIndex((section) => section.category === category);
    }
    function getOptionDefaults(scoreboard, fop = "") {
      const optionDefaults = {};
      scoreboard?.options?.forEach((opt) => {
        const platformValue = fop && opt.perPlatform && opt.platforms && Object.prototype.hasOwnProperty.call(opt.platforms, fop);
        optionDefaults[opt.key] = platformValue ? opt.platforms[fop] : opt.default;
      });
      return optionDefaults;
    }
    function getOptionContextKey(fop = "") {
      return fop ?? "";
    }
    function hasPlatformSettings(scoreboard) {
      return !isCompetitionWideScoreboard(scoreboard) && !scoreboard?.standalone && (scoreboard?.options || []).some((option) => option.perPlatform);
    }
    function optionsInDialog(scoreboard, fop = "") {
      const options = scoreboard?.options || [];
      if (!hasPlatformSettings(scoreboard)) return options;
      return options.filter((option) => fop ? option.perPlatform : !option.perPlatform);
    }
    function optionsFor(type, fop = "") {
      const own = scoreboardOptions[type]?.[getOptionContextKey(fop)] || {};
      const scoreboard = data.scoreboards.find((candidate) => candidate.type === type);
      if (!fop || !hasPlatformSettings(scoreboard)) return own;
      const event = scoreboardOptions[type]?.[""] || {};
      const eventKeys = (scoreboard.options || []).filter((option) => !option.perPlatform).map((option) => option.key);
      return {
        ...own,
        ...Object.fromEntries(eventKeys.filter((key) => key in event).map((key) => [key, event[key]]))
      };
    }
    function isCompetitionWideScoreboard(scoreboard) {
      return scoreboard?.fopRequired === false;
    }
    function getSingleLauncherLabel(scoreboard) {
      return scoreboard?.standalone ? "Open" : "All Platforms";
    }
    function getOptionsButtonTitle(scoreboard, fop = "") {
      if (scoreboard?.standalone) {
        return "Configure options";
      }
      if (!fop || scoreboard?.fopRequired === false) {
        return scoreboard?.category === "documents" ? "Configure document options" : "Configure competition-wide options";
      }
      return scoreboard?.category === "documents" ? `Configure document options for Platform ${fop}` : `Configure options for Platform ${fop}`;
    }
    let defaultsInitialized = false;
    let confirmedFops = data.hasConfirmedFops ?? false;
    const defaultPageTitle = data.builtIn ? "OWLCMS Plug-ins" : "OWLCMS Tracker";
    function getCardUrl(scoreboard, fop) {
      if (!scoreboard.instanceOf) return getScoreboardUrl(scoreboard.type, fop);
      return `/${scoreboard.type}${fop && scoreboard.fopRequired !== false ? `?fop=${encodeURIComponent(fop)}` : ""}`;
    }
    function getScoreboardUrl(type, fop) {
      const options = optionsFor(type, fop);
      const params = new URLSearchParams();
      const scoreboard = data.scoreboards.find((s) => s.type === type);
      if (fop && scoreboard?.fopRequired !== false) {
        params.append("fop", fop);
      }
      Object.entries(options).forEach(([key, value]) => {
        const optionConfig = scoreboard?.options?.find((opt) => opt.key === key);
        if (optionConfig?.type === "password") return;
        const defaultValue = optionConfig?.default;
        if (value !== defaultValue && isSent(optionConfig, value)) {
          params.append(key, value);
        }
      });
      return `/${type}?${params.toString()}`;
    }
    data.languageNames || {};
    data.availableLocales || [];
    configuredCategoryOrder = Array.isArray(data.landingPageCategories) ? data.landingPageCategories : [];
    visibleScoreboards = data.scoreboards.filter((scoreboard) => scoreboard.order !== -1 && !scoreboard.instanceOf);
    scoreboardsByCategory = visibleScoreboards.reduce(
      (groups, scoreboard) => {
        const category = scoreboard?.category || "";
        if (!groups[category]) {
          groups[category] = [];
        }
        groups[category].push(scoreboard);
        return groups;
      },
      {}
    );
    categorySections = configuredCategoryOrder.map((section) => ({
      ...section,
      scoreboards: [...scoreboardsByCategory[section.category] || []].sort(sortScoreboards)
    })).filter((section) => section.scoreboards.length > 0);
    categoryOrder = (cat) => {
      const index = getCategoryIndex(cat);
      return index;
    };
    if (!defaultsInitialized && data.scoreboards?.length) {
      const initialOptions = {};
      data.scoreboards.forEach((scoreboard) => {
        initialOptions[scoreboard.type] = {};
        if (isCompetitionWideScoreboard(scoreboard) || scoreboard.standalone || hasPlatformSettings(scoreboard)) {
          initialOptions[scoreboard.type][""] = getOptionDefaults(scoreboard);
        }
        data.fops?.forEach((fop) => {
          initialOptions[scoreboard.type][fop] = getOptionDefaults(scoreboard, fop);
        });
      });
      scoreboardOptions = initialOptions;
      defaultsInitialized = true;
    }
    pageTitle = confirmedFops && data.competitionName && data.competitionName !== "OWLCMS Competition" ? data.competitionName : defaultPageTitle;
    versionInfo = data.versionInfo || {};
    versionLabel = versionInfo.trackerVersion ? `v${versionInfo.trackerVersion} · ${versionInfo.trackerCommit || "unknown"} · core ${versionInfo.trackerCoreVersion || "unknown"}` : "";
    versionTitle = versionInfo.trackerVersion ? `tracker ${versionInfo.trackerVersion} (${versionInfo.trackerCommit || "unknown"})
tracker-core ${versionInfo.trackerCoreVersion || "unknown"} (${versionInfo.trackerCoreCommit || "unknown"})
built ${versionInfo.builtAt || "unknown"}` : "";
    Boolean(showModal) && hasUnsavedChanges(optionsInDialog(modalScoreboard, modalFop), scoreboardOptions[modalScoreboard.type]?.[modalFop], getOptionDefaults(modalScoreboard, modalFop));
    function competitionChoice($$renderer3, card, scoreboard) {
      if (scoreboard && card.hasInstances) {
        $$renderer3.push("<!--[-->");
        $$renderer3.push(`<div class="lumo-field instance-choice svelte-1uha8ag">`);
        $$renderer3.select(
          {
            "aria-label": "Competition",
            value: scoreboard.type,
            class: ""
          },
          ($$renderer4) => {
            $$renderer4.push(`<!--[-->`);
            const each_array = ensure_array_like(instancesOf(data.scoreboards, card));
            for (let $$index = 0, $$length = each_array.length; $$index < $$length; $$index++) {
              let instance = each_array[$$index];
              $$renderer4.option({ value: instance.type }, ($$renderer5) => {
                $$renderer5.push(`${escape_html(instance.instanceName)}`);
              });
            }
            $$renderer4.push(`<!--]-->`);
          },
          "svelte-1uha8ag"
        );
        $$renderer3.push(`</div>`);
      } else {
        $$renderer3.push("<!--[!-->");
        if (card.hasInstances) {
          $$renderer3.push("<!--[-->");
          $$renderer3.push(`<div class="instance-none svelte-1uha8ag">No competition yet</div>`);
        } else {
          $$renderer3.push("<!--[!-->");
        }
        $$renderer3.push(`<!--]-->`);
      }
      $$renderer3.push(`<!--]-->`);
    }
    function newInstanceButton($$renderer3, card) {
      if (card.hasInstances) {
        $$renderer3.push("<!--[-->");
        $$renderer3.push(`<button type="button" class="lumo-btn lumo-btn-secondary" title="Create one for another competition, with the standard files and settings">New</button>`);
      } else {
        $$renderer3.push("<!--[!-->");
      }
      $$renderer3.push(`<!--]-->`);
    }
    head($$renderer2, ($$renderer3) => {
      $$renderer3.title(($$renderer4) => {
        $$renderer4.push(`<title>${escape_html(pageTitle)}</title>`);
      });
    });
    $$renderer2.push(`<div class="lumo-app"${attr("data-color-scheme", store_get($$store_subs ??= {}, "$colorScheme", colorScheme))}><header class="lumo-navbar"><div class="lumo-navbar-inner"><div class="lumo-navbar-brand"><img src="/left.png" alt="OWLCMS" class="navbar-logo svelte-1uha8ag"/> <h1 class="lumo-navbar-title">${escape_html(pageTitle)}</h1></div> <div class="lumo-navbar-actions">`);
    {
      $$renderer2.push("<!--[!-->");
      if (confirmedFops) {
        $$renderer2.push("<!--[-->");
        $$renderer2.push(`<span class="lumo-badge lumo-badge-success">Connected · ${escape_html(data.fops.length)} ${escape_html(data.fops.length === 1 ? "platform" : "platforms")}</span>`);
      } else {
        $$renderer2.push("<!--[!-->");
        $$renderer2.push(`<span class="lumo-badge lumo-badge-warning">Waiting for OWLCMS</span>`);
      }
      $$renderer2.push(`<!--]-->`);
    }
    $$renderer2.push(`<!--]--> `);
    if (versionLabel) {
      $$renderer2.push("<!--[-->");
      $$renderer2.push(`<span class="lumo-text-secondary version-stamp svelte-1uha8ag"${attr("title", versionTitle)}>${escape_html(versionLabel)}</span>`);
    } else {
      $$renderer2.push("<!--[!-->");
    }
    $$renderer2.push(`<!--]--> <button type="button" class="lumo-btn lumo-btn-tertiary lumo-btn-icon"${attr("title", store_get($$store_subs ??= {}, "$colorScheme", colorScheme) === "dark" ? "Switch to light theme" : "Switch to dark theme")}${attr("aria-label", store_get($$store_subs ??= {}, "$colorScheme", colorScheme) === "dark" ? "Switch to light theme" : "Switch to dark theme")}>`);
    if (store_get($$store_subs ??= {}, "$colorScheme", colorScheme) === "dark") {
      $$renderer2.push("<!--[-->");
      $$renderer2.push(`<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="4"></circle><path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"></path></svg>`);
    } else {
      $$renderer2.push("<!--[!-->");
      $$renderer2.push(`<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"></path></svg>`);
    }
    $$renderer2.push(`<!--]--></button></div></div></header> <main class="lumo-main">`);
    {
      $$renderer2.push("<!--[!-->");
      if (!confirmedFops) {
        $$renderer2.push("<!--[-->");
        $$renderer2.push(`<div class="lumo-banner lumo-banner-warning" role="status"><div class="banner-body svelte-1uha8ag"><div class="lumo-banner-title">Waiting for competition data</div> <p class="banner-text svelte-1uha8ag">This page will automatically update when OWLCMS connects.</p></div></div>`);
      } else {
        $$renderer2.push("<!--[!-->");
      }
      $$renderer2.push(`<!--]-->`);
    }
    $$renderer2.push(`<!--]--> `);
    if (data.dropinProblems?.length > 0) {
      $$renderer2.push("<!--[-->");
      $$renderer2.push(`<div class="lumo-banner lumo-banner-error" role="alert"><div class="banner-body svelte-1uha8ag"><div class="lumo-banner-title">Plugins with errors</div> <!--[-->`);
      const each_array_1 = ensure_array_like(data.dropinProblems);
      for (let $$index_1 = 0, $$length = each_array_1.length; $$index_1 < $$length; $$index_1++) {
        let problem = each_array_1[$$index_1];
        $$renderer2.push(`<p class="banner-text svelte-1uha8ag"><strong>${escape_html(problem.plugin)}</strong>: ${escape_html(problem.message)}`);
        if (problem.previousInUse) {
          $$renderer2.push("<!--[-->");
          $$renderer2.push(`. Using the previous version.`);
        } else {
          $$renderer2.push("<!--[!-->");
        }
        $$renderer2.push(`<!--]--></p>`);
      }
      $$renderer2.push(`<!--]--></div></div>`);
    } else {
      $$renderer2.push("<!--[!-->");
    }
    $$renderer2.push(`<!--]--> <div class="categories-stack svelte-1uha8ag"><!--[-->`);
    const each_array_2 = ensure_array_like(categorySections);
    for (let $$index_6 = 0, $$length = each_array_2.length; $$index_6 < $$length; $$index_6++) {
      let section = each_array_2[$$index_6];
      $$renderer2.push(`<section${attr_class("lumo-section svelte-1uha8ag", void 0, { "documents-section": section.category === "documents" })}${attr_style("", { order: categoryOrder(section.category) })}><button type="button" class="lumo-details-summary"${attr("aria-expanded", expandedCategory === section.category)}><svg class="lumo-details-chevron" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 4l4 4-4 4"></path></svg> <span class="category-heading svelte-1uha8ag">${escape_html(section.title)}</span> <span class="lumo-badge category-count svelte-1uha8ag">${escape_html(section.scoreboards.length)}</span></button> `);
      if (expandedCategory === section.category) {
        $$renderer2.push("<!--[-->");
        $$renderer2.push(`<div class="scoreboards-grid svelte-1uha8ag"><!--[-->`);
        const each_array_3 = ensure_array_like(section.scoreboards);
        for (let $$index_5 = 0, $$length2 = each_array_3.length; $$index_5 < $$length2; $$index_5++) {
          let card = each_array_3[$$index_5];
          const scoreboard = card.hasInstances ? chosenInstance(data.scoreboards, card, chosenInstances) : card;
          if (section.category === "documents") {
            $$renderer2.push("<!--[-->");
            $$renderer2.push(`<article class="lumo-card scoreboard-card document-card svelte-1uha8ag"><h3 class="card-title svelte-1uha8ag">${escape_html(card.name)}</h3> <p class="card-description svelte-1uha8ag">${html(card.description)}</p> `);
            competitionChoice($$renderer2, card, scoreboard);
            $$renderer2.push(`<!----> `);
            if (scoreboard) {
              $$renderer2.push("<!--[-->");
              $$renderer2.push(`<div class="fop-links svelte-1uha8ag">`);
              if (confirmedFops) {
                $$renderer2.push("<!--[-->");
                if (scoreboard.fopRequired === false) {
                  $$renderer2.push("<!--[-->");
                  $$renderer2.push(`<div class="fop-list svelte-1uha8ag"><div class="fop-row svelte-1uha8ag"><a${attr("href", getCardUrl(scoreboard, null))} class="lumo-btn lumo-btn-primary fop-link svelte-1uha8ag" target="_blank" rel="noopener noreferrer">${escape_html(card.hasInstances ? "Open" : "Generate")}</a> `);
                  if (scoreboard.additionalDependencies?.includes("puppeteer-core")) {
                    $$renderer2.push("<!--[-->");
                    $$renderer2.push(`<div class="pdf-btn-container svelte-1uha8ag"><a${attr("href", `/api/generate-pdf?type=${stringify(scoreboard.type)}`)} data-sveltekit-reload="" class="lumo-btn lumo-btn-error pdf-btn svelte-1uha8ag" title="Please be patient, PDF generation can take a minute"><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><polyline points="14 2 14 8 20 8"></polyline></svg> PDF</a></div>`);
                  } else {
                    $$renderer2.push("<!--[!-->");
                  }
                  $$renderer2.push(`<!--]--> `);
                  if (scoreboard.options && scoreboard.options.length > 0) {
                    $$renderer2.push("<!--[-->");
                    $$renderer2.push(`<button type="button" class="lumo-btn lumo-btn-secondary options-btn svelte-1uha8ag"${attr("title", getOptionsButtonTitle(scoreboard))}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="3"></circle><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"></path></svg> Options</button>`);
                  } else {
                    $$renderer2.push("<!--[!-->");
                  }
                  $$renderer2.push(`<!--]--> `);
                  newInstanceButton($$renderer2, card);
                  $$renderer2.push(`<!----></div></div>`);
                } else {
                  $$renderer2.push("<!--[!-->");
                  if (scoreboard.fopRequired === "optional") {
                    $$renderer2.push("<!--[-->");
                    $$renderer2.push(`<div class="fop-subheading svelte-1uha8ag">Document Views</div> <div class="fop-list svelte-1uha8ag"><!--[-->`);
                    const each_array_4 = ensure_array_like(data.fops);
                    for (let $$index_2 = 0, $$length3 = each_array_4.length; $$index_2 < $$length3; $$index_2++) {
                      let fop = each_array_4[$$index_2];
                      $$renderer2.push(`<div class="fop-row svelte-1uha8ag"><a${attr("href", getCardUrl(scoreboard, fop))} class="lumo-btn lumo-btn-primary fop-link svelte-1uha8ag" target="_blank" rel="noopener noreferrer">Platform ${escape_html(fop)}</a> `);
                      if (scoreboard.options && scoreboard.options.length > 0) {
                        $$renderer2.push("<!--[-->");
                        $$renderer2.push(`<button type="button" class="lumo-btn lumo-btn-secondary options-btn svelte-1uha8ag"${attr("title", getOptionsButtonTitle(scoreboard, fop))}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="3"></circle><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"></path></svg> Options</button>`);
                      } else {
                        $$renderer2.push("<!--[!-->");
                      }
                      $$renderer2.push(`<!--]--></div>`);
                    }
                    $$renderer2.push(`<!--]--> <div class="fop-row svelte-1uha8ag"><a${attr("href", getCardUrl(scoreboard, null))} class="lumo-btn lumo-btn-secondary fop-link svelte-1uha8ag" target="_blank" rel="noopener noreferrer">All Platforms</a></div></div>`);
                  } else {
                    $$renderer2.push("<!--[!-->");
                    $$renderer2.push(`<div class="fop-subheading svelte-1uha8ag">Document Views</div> <div class="fop-list svelte-1uha8ag"><!--[-->`);
                    const each_array_5 = ensure_array_like(data.fops);
                    for (let $$index_3 = 0, $$length3 = each_array_5.length; $$index_3 < $$length3; $$index_3++) {
                      let fop = each_array_5[$$index_3];
                      $$renderer2.push(`<div class="fop-row svelte-1uha8ag"><a${attr("href", getCardUrl(scoreboard, fop))} class="lumo-btn lumo-btn-primary fop-link svelte-1uha8ag" target="_blank" rel="noopener noreferrer">Platform ${escape_html(fop)}</a> `);
                      if (scoreboard.options && scoreboard.options.length > 0) {
                        $$renderer2.push("<!--[-->");
                        $$renderer2.push(`<button type="button" class="lumo-btn lumo-btn-secondary options-btn svelte-1uha8ag"${attr("title", getOptionsButtonTitle(scoreboard, fop))}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="3"></circle><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"></path></svg> Options</button>`);
                      } else {
                        $$renderer2.push("<!--[!-->");
                      }
                      $$renderer2.push(`<!--]--></div>`);
                    }
                    $$renderer2.push(`<!--]--></div>`);
                  }
                  $$renderer2.push(`<!--]-->`);
                }
                $$renderer2.push(`<!--]-->`);
              } else {
                $$renderer2.push("<!--[!-->");
                $$renderer2.push(`<div class="fop-list svelte-1uha8ag"><div class="fop-wait-pill svelte-1uha8ag">Awaiting OWLCMS connection…</div></div>`);
              }
              $$renderer2.push(`<!--]--></div>`);
            } else {
              $$renderer2.push("<!--[!-->");
            }
            $$renderer2.push(`<!--]--> `);
            if (card.hasInstances && !(scoreboard && confirmedFops && scoreboard.fopRequired === false)) {
              $$renderer2.push("<!--[-->");
              $$renderer2.push(`<div class="fop-row instance-new svelte-1uha8ag">`);
              newInstanceButton($$renderer2, card);
              $$renderer2.push(`<!----></div>`);
            } else {
              $$renderer2.push("<!--[!-->");
            }
            $$renderer2.push(`<!--]--></article>`);
          } else {
            $$renderer2.push("<!--[!-->");
            $$renderer2.push(`<article class="lumo-card scoreboard-card svelte-1uha8ag"><h3 class="card-title svelte-1uha8ag">${escape_html(card.name)}</h3> <p class="card-description svelte-1uha8ag">${html(card.description)}</p> `);
            competitionChoice($$renderer2, card, scoreboard);
            $$renderer2.push(`<!----> `);
            if (scoreboard) {
              $$renderer2.push("<!--[-->");
              $$renderer2.push(`<div class="fop-links svelte-1uha8ag">`);
              if (scoreboard.standalone || isCompetitionWideScoreboard(scoreboard)) {
                $$renderer2.push("<!--[-->");
                $$renderer2.push(`<div class="fop-list svelte-1uha8ag"><div class="fop-row svelte-1uha8ag"><a${attr("href", getCardUrl(scoreboard, ""))} class="lumo-btn lumo-btn-primary fop-link svelte-1uha8ag" target="_blank" rel="noopener noreferrer">${escape_html(getSingleLauncherLabel(scoreboard))}</a> `);
                if (scoreboard.options && scoreboard.options.length > 0) {
                  $$renderer2.push("<!--[-->");
                  $$renderer2.push(`<button type="button" class="lumo-btn lumo-btn-secondary options-btn svelte-1uha8ag"${attr("title", getOptionsButtonTitle(scoreboard))}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="3"></circle><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"></path></svg> Options</button>`);
                } else {
                  $$renderer2.push("<!--[!-->");
                }
                $$renderer2.push(`<!--]--> `);
                newInstanceButton($$renderer2, card);
                $$renderer2.push(`<!----></div></div>`);
              } else {
                $$renderer2.push("<!--[!-->");
                if (confirmedFops) {
                  $$renderer2.push("<!--[-->");
                  if (hasPlatformSettings(scoreboard)) {
                    $$renderer2.push("<!--[-->");
                    $$renderer2.push(`<div class="fop-list event-settings svelte-1uha8ag"><div class="fop-row svelte-1uha8ag"><button type="button" class="lumo-btn lumo-btn-secondary event-settings-btn svelte-1uha8ag" title="Settings shared by all platforms">Event Settings</button> `);
                    newInstanceButton($$renderer2, card);
                    $$renderer2.push(`<!----></div></div>`);
                  } else {
                    $$renderer2.push("<!--[!-->");
                  }
                  $$renderer2.push(`<!--]--> <div class="fop-subheading svelte-1uha8ag">Select Platform</div> <div class="fop-list svelte-1uha8ag"><!--[-->`);
                  const each_array_6 = ensure_array_like(data.fops);
                  for (let $$index_4 = 0, $$length3 = each_array_6.length; $$index_4 < $$length3; $$index_4++) {
                    let fop = each_array_6[$$index_4];
                    $$renderer2.push(`<div class="fop-row svelte-1uha8ag"><a${attr("href", getCardUrl(scoreboard, fop))} class="lumo-btn lumo-btn-primary fop-link svelte-1uha8ag" target="_blank" rel="noopener noreferrer">Platform ${escape_html(fop)}</a> `);
                    if (scoreboard.options && scoreboard.options.length > 0) {
                      $$renderer2.push("<!--[-->");
                      $$renderer2.push(`<button type="button" class="lumo-btn lumo-btn-secondary options-btn svelte-1uha8ag"${attr("title", getOptionsButtonTitle(scoreboard, fop))}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="3"></circle><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"></path></svg> Options</button>`);
                    } else {
                      $$renderer2.push("<!--[!-->");
                    }
                    $$renderer2.push(`<!--]--></div>`);
                  }
                  $$renderer2.push(`<!--]--></div>`);
                } else {
                  $$renderer2.push("<!--[!-->");
                  $$renderer2.push(`<div class="fop-list svelte-1uha8ag"><div class="fop-wait-pill svelte-1uha8ag">Awaiting OWLCMS connection…</div></div>`);
                }
                $$renderer2.push(`<!--]-->`);
              }
              $$renderer2.push(`<!--]--></div>`);
            } else {
              $$renderer2.push("<!--[!-->");
            }
            $$renderer2.push(`<!--]--> `);
            if (card.hasInstances && !(scoreboard && (scoreboard.standalone || isCompetitionWideScoreboard(scoreboard) || confirmedFops && hasPlatformSettings(scoreboard)))) {
              $$renderer2.push("<!--[-->");
              $$renderer2.push(`<div class="fop-row instance-new svelte-1uha8ag">`);
              newInstanceButton($$renderer2, card);
              $$renderer2.push(`<!----></div>`);
            } else {
              $$renderer2.push("<!--[!-->");
            }
            $$renderer2.push(`<!--]--></article>`);
          }
          $$renderer2.push(`<!--]-->`);
        }
        $$renderer2.push(`<!--]--></div>`);
      } else {
        $$renderer2.push("<!--[!-->");
      }
      $$renderer2.push(`<!--]--></section>`);
    }
    $$renderer2.push(`<!--]--></div></main> `);
    {
      $$renderer2.push("<!--[!-->");
    }
    $$renderer2.push(`<!--]--> `);
    if (toasts.length > 0) {
      $$renderer2.push("<!--[-->");
      $$renderer2.push(`<div class="lumo-toast-container" aria-live="polite"><!--[-->`);
      const each_array_17 = ensure_array_like(toasts);
      for (let $$index_17 = 0, $$length = each_array_17.length; $$index_17 < $$length; $$index_17++) {
        let toast = each_array_17[$$index_17];
        $$renderer2.push(`<div${attr_class(`lumo-toast lumo-toast-${stringify(toast.variant)}`, "svelte-1uha8ag")} role="status"><span>${escape_html(toast.message)}</span> <button type="button" class="lumo-toast-close" aria-label="Dismiss notification">×</button></div>`);
      }
      $$renderer2.push(`<!--]--></div>`);
    } else {
      $$renderer2.push("<!--[!-->");
    }
    $$renderer2.push(`<!--]--></div>`);
    if ($$store_subs) unsubscribe_stores($$store_subs);
    bind_props($$props, { data });
  });
}

export { _page as default };
//# sourceMappingURL=_page.svelte-eDDcm81r.js.map
