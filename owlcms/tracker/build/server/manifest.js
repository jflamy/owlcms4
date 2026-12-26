const manifest = (() => {
function __memo(fn) {
	let value;
	return () => value ??= (value = fn());
}

return {
	appDir: "_app",
	appPath: "_app",
	assets: new Set(["combined-displays.html","favicon.svg","left.png","paged.polyfill.js","plugin-runtime/app/environment.js","plugin-runtime/app/stores.js","plugin-runtime/chunks/actions-ByFNHvWW.js","plugin-runtime/chunks/attributes-BDaqLtPj.js","plugin-runtime/chunks/class-CvpMPzfk.js","plugin-runtime/chunks/custom-element-Dub_y21y.js","plugin-runtime/chunks/each-B4sxF898.js","plugin-runtime/chunks/html-CO4IkuEJ.js","plugin-runtime/chunks/if-BxSPDKi4.js","plugin-runtime/chunks/index-DIeogL5L.js","plugin-runtime/chunks/index-DdKu5s3R.js","plugin-runtime/chunks/input-C6Wmtomm.js","plugin-runtime/chunks/lifecycle-DCuRNiOG.js","plugin-runtime/chunks/loop-BGGTUj09.js","plugin-runtime/chunks/media-query-xM7K3Rp7.js","plugin-runtime/chunks/props-CNwZAnpD.js","plugin-runtime/chunks/props-DgvSgQ46.js","plugin-runtime/chunks/slot-BYx3EFWS.js","plugin-runtime/chunks/snippet-Bhvrzxu4.js","plugin-runtime/chunks/store-flD0OyHX.js","plugin-runtime/chunks/style-CPu7nNH7.js","plugin-runtime/chunks/svelte-component-CZcqui4n.js","plugin-runtime/host.js","plugin-runtime/lib/celebrations-scoreboard-url.js","plugin-runtime/lib/celebrations-video-urls.js","plugin-runtime/lib/components/AthletesGrid.svelte.js","plugin-runtime/lib/components/CountdownTimer.svelte.js","plugin-runtime/lib/components/CurrentAttemptBar.svelte.js","plugin-runtime/lib/components/DecisionBlockBar.svelte.js","plugin-runtime/lib/components/PlatesElement.svelte.js","plugin-runtime/lib/components/PlatesGallery.svelte.js","plugin-runtime/lib/components/RecordsSection.svelte.js","plugin-runtime/lib/components/ScoreboardTimer.svelte.js","plugin-runtime/lib/components/StandardScoreboard.svelte.js","plugin-runtime/lib/components/Timer.svelte.js","plugin-runtime/lib/components/UploadList.svelte.js","plugin-runtime/lib/components/VoteLights.svelte.js","plugin-runtime/lib/decision-block-display.js","plugin-runtime/lib/decision-display.js","plugin-runtime/lib/jury-review-display.js","plugin-runtime/lib/option-visibility.js","plugin-runtime/lib/pdf-filenames.js","plugin-runtime/lib/plugin-upload.js","plugin-runtime/lib/sinclair-coefficients.js","plugin-runtime/lib/sse-client.js","plugin-runtime/lib/stores.js","plugin-runtime/lib/theme.js","plugin-runtime/lib/timer-logic.js","plugin-runtime/svelte/animate.js","plugin-runtime/svelte/easing.js","plugin-runtime/svelte/internal/client.js","plugin-runtime/svelte/internal/disclose-version.js","plugin-runtime/svelte/internal/flags/legacy.js","plugin-runtime/svelte/motion.js","plugin-runtime/svelte/reactivity.js","plugin-runtime/svelte/store.js","plugin-runtime/svelte/transition.js","plugin-runtime/svelte.js"]),
	mimeTypes: {".html":"text/html",".svg":"image/svg+xml",".png":"image/png",".js":"text/javascript",".xlsx":""},
	_: {
		client: {start:"_app/immutable/entry/start.DGi0j6MX.js",app:"_app/immutable/entry/app.BSKTlMRa.js",imports:["_app/immutable/entry/start.DGi0j6MX.js","_app/immutable/chunks/DCeAr9uM.js","_app/immutable/chunks/CUni5J-S.js","_app/immutable/chunks/PXmWlm-i.js","_app/immutable/entry/app.BSKTlMRa.js","_app/immutable/chunks/B02OzE3Q.js","_app/immutable/chunks/PXmWlm-i.js","_app/immutable/chunks/CUni5J-S.js","_app/immutable/chunks/CWj6FrbW.js","_app/immutable/chunks/CeLKj0z5.js"],stylesheets:[],fonts:[],uses_env_dynamic_public:false},
		nodes: [
			__memo(() => import('./chunks/0-COLosJGJ.js')),
			__memo(() => import('./chunks/1-R6hR_2K3.js')),
			__memo(() => import('./chunks/2-zcvmsfBK.js')),
			__memo(() => import('./chunks/3-CLN9fas4.js'))
		],
		remotes: {
			
		},
		routes: [
			{
				id: "/",
				pattern: /^\/$/,
				params: [],
				page: { layouts: [0,], errors: [1,], leaf: 2 },
				endpoint: null
			},
			{
				id: "/api/celebrations-media/[source]/[clip]",
				pattern: /^\/api\/celebrations-media\/([^/]+?)\/([^/]+?)\/?$/,
				params: [{"name":"source","optional":false,"rest":false,"chained":false},{"name":"clip","optional":false,"rest":false,"chained":false}],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-DQWEBHPc.js'))
			},
			{
				id: "/api/client-log",
				pattern: /^\/api\/client-log\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-Dyy0iFyJ.js'))
			},
			{
				id: "/api/client-stream",
				pattern: /^\/api\/client-stream\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-D925wUzT.js'))
			},
			{
				id: "/api/config",
				pattern: /^\/api\/config\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-6PR4L8XF.js'))
			},
			{
				id: "/api/generate-pdf",
				pattern: /^\/api\/generate-pdf\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-yjBnh1e-.js'))
			},
			{
				id: "/api/health",
				pattern: /^\/api\/health\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-BN3BHFug.js'))
			},
			{
				id: "/api/plugin-action",
				pattern: /^\/api\/plugin-action\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-CMKWbG8C.js'))
			},
			{
				id: "/api/plugin-asset",
				pattern: /^\/api\/plugin-asset\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-70PYsxvb.js'))
			},
			{
				id: "/api/refresh",
				pattern: /^\/api\/refresh\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-DGqUQYa9.js'))
			},
			{
				id: "/api/scoreboard",
				pattern: /^\/api\/scoreboard\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-JIfdfVw0.js'))
			},
			{
				id: "/api/status",
				pattern: /^\/api\/status\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-B2tQIhUc.js'))
			},
			{
				id: "/api/test-athlete-getters",
				pattern: /^\/api\/test-athlete-getters\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-C4TPwIP7.js'))
			},
			{
				id: "/config",
				pattern: /^\/config\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-Czph2Ox1.js'))
			},
			{
				id: "/database",
				pattern: /^\/database\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-BwypTk_m.js'))
			},
			{
				id: "/favicon.png",
				pattern: /^\/favicon\.png\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-BnqoTiBm.js'))
			},
			{
				id: "/local/flags/[filename]",
				pattern: /^\/local\/flags\/([^/]+?)\/?$/,
				params: [{"name":"filename","optional":false,"rest":false,"chained":false}],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-CXbhlGTC.js'))
			},
			{
				id: "/local/[plugin]/files/[file]",
				pattern: /^\/local\/([^/]+?)\/files\/([^/]+?)\/?$/,
				params: [{"name":"plugin","optional":false,"rest":false,"chained":false},{"name":"file","optional":false,"rest":false,"chained":false}],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-CdhQlLpW.js'))
			},
			{
				id: "/plugins/[...path]",
				pattern: /^\/plugins(?:\/([^]*))?\/?$/,
				params: [{"name":"path","optional":false,"rest":true,"chained":true}],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-d4aXHIoJ.js'))
			},
			{
				id: "/robots.txt",
				pattern: /^\/robots\.txt\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-B88Adt7x.js'))
			},
			{
				id: "/ws",
				pattern: /^\/ws\/?$/,
				params: [],
				page: null,
				endpoint: __memo(() => import('./chunks/_server-Bmt--Tfo.js'))
			},
			{
				id: "/[...scoreboard=scoreboard]",
				pattern: /^(?:\/([^]*))?\/?$/,
				params: [{"name":"scoreboard","matcher":"scoreboard","optional":false,"rest":true,"chained":true}],
				page: { layouts: [0,], errors: [1,], leaf: 3 },
				endpoint: null
			}
		],
		prerendered_routes: new Set([]),
		matchers: async () => {
			const { match: scoreboard } = await import ('./chunks/scoreboard-YLS3-4j4.js');
			return { scoreboard };
		},
		server_assets: {"_app/immutable/assets/Athletes_A4.D8bXVXxs.xlsx":57278,"_app/immutable/assets/Coaches_A4.dfXIaauA.xlsx":51749,"_app/immutable/assets/TOs_A4.DDGAWMGC.xlsx":51753}
	}
}
})();

const prerendered = new Set([]);

const base = "";

export { base, manifest, prerendered };
//# sourceMappingURL=manifest.js.map
