(function (globalScope) {
  'use strict';

  var UPSTREAM_TIZENTUBE_URL =
    'https://cdn.jsdelivr.net/npm/@foxreis/tizentube/dist/userScript.js';
  var UPSTREAM_COBALT_RELEASE_API =
    'https://api.github.com/repos/reisxd/TizenTubeCobalt/releases/latest';
  var TLDW_RELEASES_API =
    'https://api.github.com/repos/NiltonVolpato/youtube-tldw/releases';
  var COBALT_TAG_PREFIX = 'cobalt-';
  var TLDW_ACTION = 'TLDW_SUMMARIZE';
  var TLDW_SENTINEL_TITLE = '__TLDW__';
  var TLDW_MENU_LABEL = 'Summarize (TL;DW)';
  var YOUTUBE_VIDEO_ID_PATTERN = /^[A-Za-z0-9_-]{11}$/;
  var WRAPPED_MARKER = '__tldwWrapped';
  var LAUNCH_DEBOUNCE_MS = 1000;
  var lastLaunch = { videoId: null, timestamp: 0 };

  function isValidVideoId(candidate) {
    return typeof candidate === 'string' && YOUTUBE_VIDEO_ID_PATTERN.test(candidate);
  }

  function extractVideoIdFromMenu(menuItems, showMenuCommand, ownerNode) {
    if (showMenuCommand && isValidVideoId(showMenuCommand.contentId)) {
      return showMenuCommand.contentId;
    }

    if (ownerNode) {
      var directId =
        ownerNode.contentId ||
        (ownerNode.onSelectCommand &&
          ownerNode.onSelectCommand.watchEndpoint &&
          ownerNode.onSelectCommand.watchEndpoint.videoId) ||
        (ownerNode.rendererContext &&
          ownerNode.rendererContext.commandContext &&
          ownerNode.rendererContext.commandContext.onTap &&
          ownerNode.rendererContext.commandContext.onTap.innertubeCommand &&
          ownerNode.rendererContext.commandContext.onTap.innertubeCommand.watchEndpoint &&
          ownerNode.rendererContext.commandContext.onTap.innertubeCommand.watchEndpoint.videoId);
      if (isValidVideoId(directId)) {
        return directId;
      }
    }

    if (Array.isArray(menuItems)) {
      for (var i = 0; i < menuItems.length; i++) {
        var entry = menuItems[i];
        var watchVideoId =
          entry &&
          entry.menuNavigationItemRenderer &&
          entry.menuNavigationItemRenderer.navigationEndpoint &&
          entry.menuNavigationItemRenderer.navigationEndpoint.watchEndpoint &&
          entry.menuNavigationItemRenderer.navigationEndpoint.watchEndpoint.videoId;
        if (isValidVideoId(watchVideoId)) {
          return watchVideoId;
        }
      }
    }

    return null;
  }

  function isNonVideoOwner(owner) {
    if (!owner || !owner.node || typeof owner.node !== 'object') {
      return false;
    }
    var ownerNode = owner.node;
    if (owner.type === 'lockupViewModel') {
      return (
        typeof ownerNode.contentType === 'string' &&
        ownerNode.contentType !== 'LOCKUP_CONTENT_TYPE_VIDEO'
      );
    }
    if (owner.type === 'tileRenderer') {
      if (
        typeof ownerNode.style === 'string' &&
        ownerNode.style !== 'TILE_STYLE_YTLR_DEFAULT'
      ) {
        return true;
      }
      if (
        typeof ownerNode.contentType === 'string' &&
        ownerNode.contentType !== 'TILE_CONTENT_TYPE_VIDEO'
      ) {
        return true;
      }
    }
    return false;
  }

  function buildTldwMenuItem(videoId) {
    return {
      menuServiceItemRenderer: {
        text: {
          runs: [{ text: TLDW_MENU_LABEL }]
        },
        serviceEndpoint: {
          clickTrackingParams: null,
          playlistEditEndpoint: {
            customAction: {
              action: TLDW_ACTION,
              parameters: { videoId: videoId }
            }
          }
        },
        trackingParams: null
      }
    };
  }

  function hasTldwMenuItem(menuItems) {
    for (var i = 0; i < menuItems.length; i++) {
      var item = menuItems[i];
      var action =
        item &&
        item.menuServiceItemRenderer &&
        item.menuServiceItemRenderer.serviceEndpoint &&
        item.menuServiceItemRenderer.serviceEndpoint.playlistEditEndpoint &&
        item.menuServiceItemRenderer.serviceEndpoint.playlistEditEndpoint.customAction &&
        item.menuServiceItemRenderer.serviceEndpoint.playlistEditEndpoint.customAction.action;
      if (action === TLDW_ACTION) {
        return true;
      }
    }
    return false;
  }

  function injectIntoShowMenuCommand(showMenuCommand, owner) {
    if (
      !showMenuCommand ||
      !showMenuCommand.menu ||
      !showMenuCommand.menu.menuRenderer ||
      !Array.isArray(showMenuCommand.menu.menuRenderer.items)
    ) {
      return;
    }

    if (isNonVideoOwner(owner)) {
      return;
    }

    var menuItems = showMenuCommand.menu.menuRenderer.items;
    if (hasTldwMenuItem(menuItems)) {
      return;
    }

    var videoId = extractVideoIdFromMenu(
      menuItems,
      showMenuCommand,
      owner ? owner.node : null
    );
    if (!videoId) {
      return;
    }

    // Place right after the primary "Play" item when present so it is visible without scrolling.
    var insertIndex = menuItems.length > 0 ? 1 : 0;
    menuItems.splice(insertIndex, 0, buildTldwMenuItem(videoId));
  }

  function injectTldwMenuItems(root) {
    if (!root || typeof root !== 'object') {
      return root;
    }

    var stack = [{ node: root, owner: null }];
    while (stack.length > 0) {
      var current = stack.pop();
      var node = current.node;
      var owner = current.owner;

      if (!node || typeof node !== 'object') {
        continue;
      }

      if (Array.isArray(node)) {
        for (var i = 0; i < node.length; i++) {
          var element = node[i];
          if (element && typeof element === 'object') {
            stack.push({ node: element, owner: owner });
          }
        }
        continue;
      }

      if (node.showMenuCommand) {
        injectIntoShowMenuCommand(node.showMenuCommand, owner);
      }

      var keys = Object.keys(node);
      for (var k = 0; k < keys.length; k++) {
        var key = keys[k];
        if (key === 'showMenuCommand') {
          continue;
        }
        var child = node[key];
        if (!child || typeof child !== 'object') {
          continue;
        }
        var nextOwner =
          key === 'tileRenderer' || key === 'lockupViewModel'
            ? { type: key, node: child }
            : owner;
        stack.push({ node: child, owner: nextOwner });
      }
    }

    return root;
  }

  function extractTldwAction(command) {
    if (!command || typeof command !== 'object') {
      return null;
    }

    var candidates = [
      command.customAction,
      command.playlistEditEndpoint && command.playlistEditEndpoint.customAction,
      command.signalAction && command.signalAction.customAction,
      command.showEngagementPanelEndpoint && command.showEngagementPanelEndpoint.customAction
    ];

    for (var i = 0; i < candidates.length; i++) {
      var candidate = candidates[i];
      if (candidate && candidate.action === TLDW_ACTION) {
        return candidate;
      }
    }
    return null;
  }

  function triggerTldwLaunch(videoId, windowRef, originalResolveCommand, nowMs) {
    if (!isValidVideoId(videoId)) {
      console.error('[YouTube TL;DW] Refusing to launch with invalid videoId:', videoId);
      return false;
    }

    var timestamp = typeof nowMs === 'number' ? nowMs : Date.now();
    if (
      lastLaunch.videoId === videoId &&
      timestamp - lastLaunch.timestamp < LAUNCH_DEBOUNCE_MS
    ) {
      return true;
    }

    if (typeof originalResolveCommand === 'function') {
      try {
        originalResolveCommand({ signalAction: { signal: 'POPUP_BACK' } });
      } catch (err) {
        console.warn('[YouTube TL;DW] Failed to dismiss context menu popup:', err);
      }
    }

    var bridge =
      windowRef &&
      windowRef.h5vcc &&
      windowRef.h5vcc.tizentube;
    if (!bridge || typeof bridge.ShowAlertDialog !== 'function') {
      console.error('[YouTube TL;DW] Cobalt bridge h5vcc.tizentube.ShowAlertDialog is unavailable.');
      return false;
    }

    lastLaunch.videoId = videoId;
    lastLaunch.timestamp = timestamp;
    var videoUrl = 'https://www.youtube.com/watch?v=' + videoId;
    bridge.ShowAlertDialog(TLDW_SENTINEL_TITLE, videoUrl);
    return true;
  }

  function resetLaunchDebounce() {
    lastLaunch.videoId = null;
    lastLaunch.timestamp = 0;
  }

  function wrapJsonParse(originalParse) {
    if (typeof originalParse !== 'function' || originalParse[WRAPPED_MARKER]) {
      return originalParse;
    }

    var wrapped = function tldwJsonParse() {
      var parsed = originalParse.apply(this, arguments);
      try {
        injectTldwMenuItems(parsed);
      } catch (err) {
        console.error('[YouTube TL;DW] Error injecting long-press menu items:', err);
      }
      return parsed;
    };
    wrapped[WRAPPED_MARKER] = true;
    return wrapped;
  }

  function wrapResolveCommand(originalResolve, instance, windowRef) {
    if (typeof originalResolve !== 'function' || originalResolve[WRAPPED_MARKER]) {
      return originalResolve;
    }

    var wrapped = function tldwResolveCommand(command) {
      var directAction = extractTldwAction(command);
      if (directAction) {
        var videoId = directAction.parameters && directAction.parameters.videoId;
        triggerTldwLaunch(videoId, windowRef, originalResolve.bind(instance));
        return true;
      }

      if (
        command &&
        command.commandExecutorCommand &&
        Array.isArray(command.commandExecutorCommand.commands)
      ) {
        var subCommands = command.commandExecutorCommand.commands;
        var matchedAction = null;
        for (var i = 0; i < subCommands.length; i++) {
          var subAction = extractTldwAction(subCommands[i]);
          if (subAction) {
            matchedAction = subAction;
            break;
          }
        }
        if (matchedAction) {
          for (var j = 0; j < subCommands.length; j++) {
            if (!extractTldwAction(subCommands[j])) {
              originalResolve.call(instance, subCommands[j]);
            }
          }
          var subVideoId = matchedAction.parameters && matchedAction.parameters.videoId;
          triggerTldwLaunch(subVideoId, windowRef, null);
          return true;
        }
      }

      return originalResolve.apply(this, arguments);
    };
    wrapped[WRAPPED_MARKER] = true;
    return wrapped;
  }

  function selectLatestCobaltRelease(releases) {
    if (!Array.isArray(releases)) {
      return null;
    }
    for (var i = 0; i < releases.length; i++) {
      var release = releases[i];
      if (
        !release ||
        release.draft ||
        release.prerelease ||
        typeof release.tag_name !== 'string' ||
        release.tag_name.indexOf(COBALT_TAG_PREFIX) !== 0
      ) {
        continue;
      }
      var normalized = {};
      var keys = Object.keys(release);
      for (var k = 0; k < keys.length; k++) {
        normalized[keys[k]] = release[keys[k]];
      }
      normalized.tag_name = release.tag_name.slice(COBALT_TAG_PREFIX.length);
      return normalized;
    }
    return null;
  }

  function extractRequestUrl(input) {
    if (typeof input === 'string') {
      return input;
    }
    if (input && typeof input.url === 'string') {
      return input.url;
    }
    return '';
  }

  function wrapFetch(originalFetch, windowRef) {
    if (typeof originalFetch !== 'function' || originalFetch[WRAPPED_MARKER]) {
      return originalFetch;
    }

    var wrapped = function tldwFetch(input, init) {
      var url = extractRequestUrl(input);
      if (url === UPSTREAM_COBALT_RELEASE_API) {
        return originalFetch.call(windowRef, TLDW_RELEASES_API, init).then(function (response) {
          if (!response.ok) {
            return response;
          }
          return response.json().then(function (releases) {
            var latestCobalt = selectLatestCobaltRelease(releases);
            if (!latestCobalt) {
              return new windowRef.Response(
                JSON.stringify({ message: 'No patched Cobalt release published yet.' }),
                { status: 404, headers: { 'Content-Type': 'application/json' } }
              );
            }
            return new windowRef.Response(JSON.stringify(latestCobalt), {
              status: 200,
              headers: { 'Content-Type': 'application/json' }
            });
          });
        });
      }
      return originalFetch.apply(this, arguments);
    };
    wrapped[WRAPPED_MARKER] = true;
    return wrapped;
  }

  function installHooks(windowRef) {
    if (!windowRef) {
      return;
    }

    if (typeof windowRef.fetch === 'function') {
      windowRef.fetch = wrapFetch(windowRef.fetch, windowRef);
    }

    if (windowRef.JSON && typeof windowRef.JSON.parse === 'function') {
      windowRef.JSON.parse = wrapJsonParse(windowRef.JSON.parse);
    }

    var yttv = windowRef._yttv;
    if (!yttv || typeof yttv !== 'object') {
      return;
    }

    for (var key in yttv) {
      var entry = yttv[key];
      if (!entry || (typeof entry !== 'object' && typeof entry !== 'function')) {
        continue;
      }
      if (entry.JSON && typeof entry.JSON.parse === 'function') {
        entry.JSON.parse = wrapJsonParse(entry.JSON.parse);
      }
      if (entry.instance && typeof entry.instance.resolveCommand === 'function') {
        entry.instance.resolveCommand = wrapResolveCommand(
          entry.instance.resolveCommand,
          entry.instance,
          windowRef
        );
      }
    }
  }

  function toTrustedScriptUrl(windowRef, url) {
    var trustedTypes = windowRef && windowRef.trustedTypes;
    if (!trustedTypes) {
      return url;
    }

    if (typeof trustedTypes.createPolicy === 'function') {
      try {
        var policy = trustedTypes.createPolicy('youtube-tldw', {
          createScriptURL: function (value) {
            return value;
          }
        });
        return policy.createScriptURL(url);
      } catch (err) {
        console.warn('[YouTube TL;DW] Could not create TrustedTypes policy:', err);
      }
    }

    if (
      trustedTypes.defaultPolicy &&
      typeof trustedTypes.defaultPolicy.createScriptURL === 'function'
    ) {
      return trustedTypes.defaultPolicy.createScriptURL(url);
    }

    return url;
  }

  function bootstrapBrowser(windowRef) {
    if (!windowRef || !windowRef.document || windowRef.__tldwBootstrapped) {
      return;
    }
    windowRef.__tldwBootstrapped = true;

    console.info('[YouTube TL;DW] Wrapper loaded; installing hooks and loading upstream TizenTube.');
    installHooks(windowRef);

    var container = windowRef.document.head || windowRef.document.documentElement;
    if (container) {
      var script = windowRef.document.createElement('script');
      var upstreamUrl = UPSTREAM_TIZENTUBE_URL + '?v=' + Date.now();
      script.src = toTrustedScriptUrl(windowRef, upstreamUrl);
      script.onload = function () {
        console.info('[YouTube TL;DW] Upstream TizenTube loaded; re-verifying hooks.');
        installHooks(windowRef);
      };
      script.onerror = function (err) {
        console.error('[YouTube TL;DW] Failed to load upstream TizenTube userscript:', err);
      };
      container.appendChild(script);
    }

    // Re-check periodically so we always sit outside upstream TizenTube's
    // JSON.parse and YouTube TV's lazily-initialized _yttv.resolveCommand.
    if (typeof windowRef.setInterval === 'function') {
      windowRef.setInterval(function () {
        installHooks(windowRef);
      }, 500);
    }
  }

  if (typeof module !== 'undefined' && module.exports) {
    module.exports = {
      TLDW_ACTION: TLDW_ACTION,
      TLDW_SENTINEL_TITLE: TLDW_SENTINEL_TITLE,
      TLDW_MENU_LABEL: TLDW_MENU_LABEL,
      buildTldwMenuItem: buildTldwMenuItem,
      extractTldwAction: extractTldwAction,
      injectTldwMenuItems: injectTldwMenuItems,
      installHooks: installHooks,
      resetLaunchDebounce: resetLaunchDebounce,
      selectLatestCobaltRelease: selectLatestCobaltRelease,
      toTrustedScriptUrl: toTrustedScriptUrl,
      triggerTldwLaunch: triggerTldwLaunch,
      wrapFetch: wrapFetch,
      wrapJsonParse: wrapJsonParse,
      wrapResolveCommand: wrapResolveCommand
    };
  } else {
    bootstrapBrowser(globalScope);
  }
})(typeof window !== 'undefined' ? window : globalThis);
