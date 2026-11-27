import test from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const tldw = require('./tldw.js');

test('injects Summarize (TL;DW) into tileRenderer long-press menu', () => {
  const payload = {
    contents: {
      tvBrowseRenderer: {
        items: [
          {
            tileRenderer: {
              style: 'TILE_STYLE_YTLR_DEFAULT',
              contentType: 'TILE_CONTENT_TYPE_VIDEO',
              contentId: 'dQw4w9WgXcQ',
              onLongPressCommand: {
                showMenuCommand: {
                  contentId: 'dQw4w9WgXcQ',
                  menu: {
                    menuRenderer: {
                      items: [{ menuNavigationItemRenderer: { text: { runs: [{ text: 'Play' }] } } }]
                    }
                  }
                }
              }
            }
          }
        ]
      }
    }
  };

  tldw.injectTldwMenuItems(payload);
  const items = payload.contents.tvBrowseRenderer.items[0].tileRenderer.onLongPressCommand
    .showMenuCommand.menu.menuRenderer.items;

  assert.equal(items.length, 2);
  assert.equal(items[1].menuServiceItemRenderer.text.runs[0].text, tldw.TLDW_MENU_LABEL);
  assert.deepEqual(
    items[1].menuServiceItemRenderer.serviceEndpoint.playlistEditEndpoint.customAction,
    { action: tldw.TLDW_ACTION, parameters: { videoId: 'dQw4w9WgXcQ' } }
  );
});

test('injects Summarize (TL;DW) into lockupViewModel long-press menu and is idempotent', () => {
  const payload = {
    lockupViewModel: {
      style: 'LOCKUP_STYLE_DEFAULT',
      contentType: 'LOCKUP_CONTENT_TYPE_VIDEO',
      contentId: 'abc123XYZ_9',
      rendererContext: {
        commandContext: {
          onLongPress: {
            innertubeCommand: {
              showMenuCommand: {
                contentId: 'abc123XYZ_9',
                menu: {
                  menuRenderer: {
                    items: []
                  }
                }
              }
            }
          }
        }
      }
    }
  };

  tldw.injectTldwMenuItems(payload);
  tldw.injectTldwMenuItems(payload);

  const items = payload.lockupViewModel.rendererContext.commandContext.onLongPress
    .innertubeCommand.showMenuCommand.menu.menuRenderer.items;
  assert.equal(items.length, 1);
  assert.equal(
    items[0].menuServiceItemRenderer.serviceEndpoint.playlistEditEndpoint.customAction.parameters.videoId,
    'abc123XYZ_9'
  );
});

test('skips non-video items such as channels and playlists', () => {
  const payload = {
    items: [
      {
        lockupViewModel: {
          contentType: 'LOCKUP_CONTENT_TYPE_PLAYLIST',
          contentId: 'PL1234567890abcdef',
          rendererContext: {
            commandContext: {
              onLongPress: {
                innertubeCommand: {
                  showMenuCommand: {
                    contentId: 'PL1234567890abcdef',
                    menu: { menuRenderer: { items: [] } }
                  }
                }
              }
            }
          }
        }
      },
      {
        tileRenderer: {
          style: 'TILE_STYLE_YTLR_CHANNEL',
          contentId: 'UC1234567890123456789012',
          onLongPressCommand: {
            showMenuCommand: {
              contentId: 'UC1234567890123456789012',
              menu: { menuRenderer: { items: [] } }
            }
          }
        }
      }
    ]
  };

  tldw.injectTldwMenuItems(payload);

  assert.equal(
    payload.items[0].lockupViewModel.rendererContext.commandContext.onLongPress.innertubeCommand
      .showMenuCommand.menu.menuRenderer.items.length,
    0
  );
  assert.equal(
    payload.items[1].tileRenderer.onLongPressCommand.showMenuCommand.menu.menuRenderer.items.length,
    0
  );
});

test('installHooks chains after TizenTube JSON.parse and dispatches TLDW_SUMMARIZE to Cobalt bridge', () => {
  const calls = [];
  const forwardedCommands = [];

  const commandHost = function CommandHost() {};
  commandHost.instance = {
    resolveCommand(cmd) {
      forwardedCommands.push(cmd);
      return 'forwarded';
    }
  };

  const mockWindow = {
    JSON: {
      parse(text) {
        return JSON.parse(text);
      }
    },
    h5vcc: {
      tizentube: {
        ShowAlertDialog(title, message) {
          calls.push({ title, message });
        }
      }
    },
    _yttv: {
      app: {
        JSON: {
          parse(text) {
            return JSON.parse(text);
          }
        }
      },
      My: commandHost
    }
  };

  tldw.installHooks(mockWindow);
  // Installing twice must not double-wrap.
  const wrappedParse = mockWindow.JSON.parse;
  const wrappedResolve = mockWindow._yttv.My.instance.resolveCommand;
  tldw.installHooks(mockWindow);
  assert.equal(mockWindow.JSON.parse, wrappedParse);
  assert.equal(mockWindow._yttv.My.instance.resolveCommand, wrappedResolve);

  const parsed = mockWindow._yttv.app.JSON.parse(
    JSON.stringify({
      tileRenderer: {
        style: 'TILE_STYLE_YTLR_DEFAULT',
        contentType: 'TILE_CONTENT_TYPE_VIDEO',
        contentId: 'videoId1234',
        onLongPressCommand: {
          showMenuCommand: {
            contentId: 'videoId1234',
            menu: { menuRenderer: { items: [] } }
          }
        }
      }
    })
  );

  const injectedCommand =
    parsed.tileRenderer.onLongPressCommand.showMenuCommand.menu.menuRenderer.items[0]
      .menuServiceItemRenderer.serviceEndpoint;

  const handled = mockWindow._yttv.My.instance.resolveCommand(injectedCommand);
  assert.equal(handled, true);
  assert.deepEqual(forwardedCommands, [{ signalAction: { signal: 'POPUP_BACK' } }]);
  assert.deepEqual(calls, [
    {
      title: '__TLDW__',
      message: 'https://www.youtube.com/watch?v=videoId1234'
    }
  ]);

  // Normal commands still pass through to original resolveCommand.
  const normalResult = mockWindow._yttv.My.instance.resolveCommand({
    watchEndpoint: { videoId: 'videoId1234' }
  });
  assert.equal(normalResult, 'forwarded');
  assert.equal(forwardedCommands.length, 2);

  // YouTube TV wraps menu item clicks inside commandExecutorCommand.commands alongside CLOSE_POPUP.
  tldw.resetLaunchDebounce();
  const executorHandled = mockWindow._yttv.My.instance.resolveCommand({
    commandExecutorCommand: {
      commands: [
        { signalAction: { signal: 'CLOSE_POPUP' } },
        injectedCommand
      ]
    }
  });
  assert.equal(executorHandled, true);
  assert.deepEqual(forwardedCommands[2], { signalAction: { signal: 'CLOSE_POPUP' } });
  assert.equal(calls.length, 2);
  assert.deepEqual(calls[1], {
    title: '__TLDW__',
    message: 'https://www.youtube.com/watch?v=videoId1234'
  });

  // Duplicate dispatch within debounce window does not re-trigger bridge.
  assert.equal(
    mockWindow._yttv.My.instance.resolveCommand({
      commandExecutorCommand: {
        commands: [
          { signalAction: { signal: 'CLOSE_POPUP' } },
          injectedCommand
        ]
      }
    }),
    true
  );
  assert.equal(calls.length, 2);
});

test('triggerTldwLaunch fails safely when bridge is missing or videoId is invalid', () => {
  assert.equal(tldw.triggerTldwLaunch('dQw4w9WgXcQ', {}, null), false);
  assert.equal(
    tldw.triggerTldwLaunch(
      'bad id!',
      { h5vcc: { tizentube: { ShowAlertDialog() { throw new Error('must not be called'); } } } },
      null
    ),
    false
  );
});

test('toTrustedScriptUrl uses TrustedTypes policy when available and falls back safely', () => {
  const createdPolicies = [];
  const mockWindow = {
    trustedTypes: {
      createPolicy(name, rules) {
        createdPolicies.push(name);
        return {
          createScriptURL(value) {
            return { trusted: true, value: rules.createScriptURL(value) };
          }
        };
      }
    }
  };

  const result = tldw.toTrustedScriptUrl(mockWindow, 'https://cdn.jsdelivr.net/test.js');
  assert.deepEqual(createdPolicies, ['youtube-tldw']);
  assert.deepEqual(result, { trusted: true, value: 'https://cdn.jsdelivr.net/test.js' });

  // Plain string fallback when trustedTypes is absent.
  assert.equal(
    tldw.toTrustedScriptUrl({}, 'https://cdn.jsdelivr.net/test.js'),
    'https://cdn.jsdelivr.net/test.js'
  );
});

test('wrapFetch redirects TizenTube Cobalt updater to patched cobalt-v* releases', async () => {
  const fetchedUrls = [];
  const mockWindow = {
    Response: globalThis.Response,
    fetch: async (url) => {
      fetchedUrls.push(url);
      if (url === 'https://api.github.com/repos/NiltonVolpato/youtube-tldw/releases') {
        return new Response(
          JSON.stringify([
            { tag_name: 'v1.0.0', draft: false, prerelease: false, assets: [] },
            { tag_name: 'cobalt-v2.0.5', draft: true, prerelease: false, assets: [] },
            {
              tag_name: 'cobalt-v2.0.4',
              draft: false,
              prerelease: false,
              published_at: '2026-11-27T00:00:00Z',
              body: 'Patched release',
              assets: [{ name: 'cobalt-arm.apk', browser_download_url: 'https://example.com/cobalt-arm.apk' }]
            }
          ]),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      return new Response('ok', { status: 200 });
    }
  };

  tldw.installHooks(mockWindow);

  const res = await mockWindow.fetch(
    'https://api.github.com/repos/reisxd/TizenTubeCobalt/releases/latest'
  );
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.tag_name, 'v2.0.4');
  assert.equal(body.assets[0].name, 'cobalt-arm.apk');
  assert.deepEqual(fetchedUrls, [
    'https://api.github.com/repos/NiltonVolpato/youtube-tldw/releases'
  ]);

  // Unrelated URLs pass through untouched.
  const other = await mockWindow.fetch('https://sponsor.ajay.app/api/skipSegments');
  assert.equal(await other.text(), 'ok');
  assert.equal(fetchedUrls[1], 'https://sponsor.ajay.app/api/skipSegments');
});
