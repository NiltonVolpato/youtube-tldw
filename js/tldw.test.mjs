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
        },
        instance: {
          resolveCommand(cmd) {
            forwardedCommands.push(cmd);
            return 'forwarded';
          }
        }
      }
    }
  };

  tldw.installHooks(mockWindow);
  // Installing twice must not double-wrap.
  const wrappedParse = mockWindow.JSON.parse;
  const wrappedResolve = mockWindow._yttv.app.instance.resolveCommand;
  tldw.installHooks(mockWindow);
  assert.equal(mockWindow.JSON.parse, wrappedParse);
  assert.equal(mockWindow._yttv.app.instance.resolveCommand, wrappedResolve);

  const parsed = mockWindow._yttv.app.JSON.parse(
    JSON.stringify({
      tileRenderer: {
        style: 'TILE_STYLE_YTLR_DEFAULT',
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

  const handled = mockWindow._yttv.app.instance.resolveCommand(injectedCommand);
  assert.equal(handled, true);
  assert.deepEqual(forwardedCommands, [{ signalAction: { signal: 'POPUP_BACK' } }]);
  assert.deepEqual(calls, [
    {
      title: '__TLDW__',
      message: 'https://www.youtube.com/watch?v=videoId1234'
    }
  ]);

  // Normal commands still pass through to original resolveCommand.
  const normalResult = mockWindow._yttv.app.instance.resolveCommand({
    watchEndpoint: { videoId: 'videoId1234' }
  });
  assert.equal(normalResult, 'forwarded');
  assert.equal(forwardedCommands.length, 2);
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
