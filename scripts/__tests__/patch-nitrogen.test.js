import { beforeAll, describe, expect, it } from 'vitest';
import { spawnSync } from 'node:child_process';
import {
  copyFileSync,
  cpSync,
  existsSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  rmSync,
  writeFileSync,
} from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';

const repoRoot = resolve(process.cwd());
const script = join(repoRoot, 'scripts/patch-nitrogen.mjs');
const fixtures = join(repoRoot, 'scripts/__tests__/fixtures');
/** Nitro generates one component header per platform, each typing the props natively. */
const headersOf = (className) =>
  ['apple', 'android'].map(
    (platform) =>
      `nitrogen/generated/${platform}/c++/include/NitroUi/private/views/${className}Component.hpp`
  );
const mmPath = (className) =>
  `nitrogen/generated/apple/c++/views/${className}Component.mm`;

/**
 * A list the script configures itself, read out of its own source so the
 * fixture trees below always declare every listed view.
 *
 * @param {string} name e.g. `CONTENT_CHILDREN_VIEWS`
 * @returns {string[]}
 */
function configuredViews(name) {
  const list = new RegExp(`export const ${name} = \\[([\\s\\S]*?)\\]`).exec(
    readFileSync(script, 'utf8')
  );
  return [...(list?.[1] ?? '').matchAll(/'(Hybrid\w+)'/g)].map((m) => m[1]);
}

const contentChildrenViews = () => configuredViews('CONTENT_CHILDREN_VIEWS');
/** The class manifest nitrogen writes; the patch reads which views exist from it. */
const CLASSES = 'nitrogen/generated/hybrid-classes.json';
const scrollShadowViews = () => configuredViews('SCROLL_SHADOW_VIEWS');

/** A generated iOS component view, cut down to what the patch reads. */
const generated = (className = 'HybridNitroUiBottomSheet') =>
  [
    `@implementation NitroUi_${className}Component {`,
    '}',
    '- (void) updateView {',
    '  [self setContentView:view];',
    '}',
    '@end',
    '',
  ].join('\n');

/**
 * A generated `*Component.hpp`, cut down to what the shadow-node step reads: the
 * aliases it matches on, and the include anchor it inserts beside.
 */
const generatedHeader = (className) =>
  [
    '#pragma once',
    '',
    '#include <NitroModules/ReactProp.hpp>',
    '#include <NitroModules/ViewComponentDescriptor.hpp>',
    '#include <NitroModules/ViewPropsHolderState.hpp>',
    '',
    `  extern const char ${className}ComponentName[];`,
    '',
    `  class ${className}Props final: public react::ViewProps {`,
    '  };',
    '',
    `  using ${className}State = nitro::ViewPropsHolderState<${className}Props>;`,
    '',
    `  using ${className}ShadowNode = react::ConcreteViewShadowNode<${className}ComponentName,`,
    `                                                                    ${className}Props /* custom props */,`,
    '                                                                    react::ViewEventEmitter /* default */,',
    `                                                                    ${className}State /* custom state */>;`,
    '',
    `  using ${className}ComponentDescriptor = nitro::ViewComponentDescriptor<${className}ShadowNode>;`,
    '',
  ].join('\n');

/**
 * A scratch tree that declares and generates every view the content-children step is
 * configured for, overriding the BottomSheet's `.mm` with `mm`.
 */
function withContentViewTree(mm, fn, { declare = true } = {}) {
  const root = mkdtempSync(join(tmpdir(), 'patch-nitrogen-sheet-'));
  try {
    mkdirSync(join(root, 'nitrogen/generated/apple/c++/views'), {
      recursive: true,
    });
    for (const platform of ['apple', 'android']) {
      mkdirSync(
        join(
          root,
          `nitrogen/generated/${platform}/c++/include/NitroUi/private/views`
        ),
        { recursive: true }
      );
    }
    writeFileSync(
      join(root, CLASSES),
      JSON.stringify({
        version: 2,
        classes: Object.fromEntries(
          (declare ? contentChildrenViews() : []).map((className) => [
            className.replace(/^Hybrid/, ''),
            {},
          ])
        ),
      })
    );
    // `mm == null` is the "nitrogen generated nothing" case the step has to fail on.
    if (mm != null) {
      for (const className of contentChildrenViews()) {
        writeFileSync(
          join(root, mmPath(className)),
          className === 'HybridNitroUiBottomSheet' ? mm : generated(className)
        );
      }
      for (const className of scrollShadowViews()) {
        for (const header of headersOf(className)) {
          writeFileSync(join(root, header), generatedHeader(className));
        }
      }
    }
    return fn(root);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
}

function runPatch(root) {
  return spawnSync(process.execPath, [script, root], {
    encoding: 'utf8',
    cwd: repoRoot,
  });
}

function withFixture(name, fn) {
  const workDir = mkdtempSync(join(tmpdir(), 'patch-nitrogen-'));
  try {
    cpSync(join(fixtures, name), workDir, { recursive: true });
    return fn(workDir);
  } finally {
    rmSync(workDir, { recursive: true, force: true });
  }
}

describe('patch-nitrogen', () => {
  beforeAll(() => {
    if (!existsSync(script)) {
      throw new Error(
        `Run jest from the repository root (looked in ${repoRoot}).`
      );
    }
  });

  // The entry-point check must survive a checkout path that needs URL
  // percent-encoding.
  it.each([
    ['a space', 't01 review space'],
    ['a hash', 't01#review'],
    ['a percent sign', 't01%review'],
    ['non-ASCII characters', 't01-prüfung'],
  ])('works from a checkout path containing %s', (_label, dirName) => {
    const base = mkdtempSync(join(tmpdir(), `${dirName}-`));
    try {
      const scriptCopy = join(base, 'patch-nitrogen.mjs');
      copyFileSync(script, scriptCopy);

      const okRoot = join(base, 'ok');
      cpSync(join(fixtures, 'sizing'), okRoot, { recursive: true });
      const patched = spawnSync(process.execPath, [scriptCopy, okRoot], {
        encoding: 'utf8',
        cwd: repoRoot,
      });
      expect(patched.status).toBe(0);
      expect(patched.stdout).toContain(
        'patched HybridNitroUiSwitchComponent.hpp'
      );

      const badRoot = join(base, 'changed-shape');
      cpSync(join(fixtures, 'sizing-changed-shape'), badRoot, {
        recursive: true,
      });
      const failed = spawnSync(process.execPath, [scriptCopy, badRoot], {
        encoding: 'utf8',
        cwd: repoRoot,
      });
      expect(failed.status).toBe(1);
      expect(failed.stderr).toContain('nitrogen changed its output shape');
    } finally {
      rmSync(base, { recursive: true, force: true });
    }
  });

  it('is a no-op when there are no Hybrid Views', () => {
    const workDir = mkdtempSync(join(tmpdir(), 'patch-nitrogen-'));
    try {
      mkdirSync(join(workDir, 'nitrogen/generated/apple/c++'), {
        recursive: true,
      });
      const result = runPatch(workDir);
      expect(result.status).toBe(0);
      expect(result.stdout).toContain('nothing to do');
    } finally {
      rmSync(workDir, { recursive: true, force: true });
    }
  });
});

describe('patch-nitrogen: intrinsic sizing', () => {
  const HEADERS = headersOf('HybridNitroUiSwitch');
  const [HPP] = HEADERS;
  const MM = mmPath('HybridNitroUiSwitch');
  const KT =
    'nitrogen/generated/android/kotlin/com/margelo/nitro/nitroui/views/HybridNitroUiSwitchManager.kt';
  const SIZED = [...HEADERS, MM, KT];
  // The same text as SIZING_MARKER in scripts/patch-nitrogen.mjs. Its absence
  // proves a refused patch wrote nothing.
  const MARKER = '// nitro-ui: intrinsic sizing';

  it.each([
    ['Apple', 0],
    ['Android', 1],
  ])(
    'repoints the state, shadow node and component descriptor aliases (%s)',
    (_platform, index) => {
      withFixture('sizing', (root) => {
        const result = runPatch(root);
        expect(result.status).toBe(0);
        const patched = readFileSync(join(root, HEADERS[index]), 'utf8');
        expect(patched).toContain('#include "NitroUiIntrinsic.hpp"');
        expect(patched).toContain(
          'using HybridNitroUiSwitchState = ::margelo::nitro::nitroui::IntrinsicViewState<HybridNitroUiSwitchProps>;'
        );
        expect(patched).toContain(
          '::margelo::nitro::nitroui::IntrinsicShadowNode<'
        );
        expect(patched).toContain(
          '::margelo::nitro::nitroui::IntrinsicComponentDescriptor<HybridNitroUiSwitchShadowNode>'
        );
        // The aliases are what the rest of the generated code uses, so the names
        // themselves must survive.
        for (const alias of [
          'HybridNitroUiSwitchState',
          'HybridNitroUiSwitchShadowNode',
          'HybridNitroUiSwitchComponentDescriptor',
        ]) {
          expect(patched).toContain(`using ${alias} =`);
        }
        // ...and the old targets must be gone, or the swap did not happen.
        expect(patched).not.toContain('nitro::ViewPropsHolderState<');
        expect(patched).not.toContain('nitro::ViewComponentDescriptor<');
        expect(patched).not.toContain('react::ConcreteViewShadowNode<');
      });
    }
  );

  it('teaches the generated iOS component view about Fabric state', () => {
    withFixture('sizing', (root) => {
      runPatch(root);
      const patched = readFileSync(join(root, MM), 'utf8');
      expect(patched).toContain('- (void)updateState:');
      expect(patched).toContain('NitroUiSizingEngine::shared().bind(');
      expect(patched).toContain(
        'HybridNitroUiSwitchComponentName, sizingState)'
      );
      expect(patched).toContain('[super updateState:state oldState:oldState];');
      // Must be inside the @implementation, not after the file's last @end.
      expect(
        patched.lastIndexOf('updateState:state oldState:oldState]')
      ).toBeLessThan(
        patched.indexOf('@end', patched.indexOf('@implementation'))
      );
    });
  });

  it('binds the generated Android manager to the sizing engine', () => {
    withFixture('sizing', (root) => {
      runPatch(root);
      const patched = readFileSync(join(root, KT), 'utf8');
      expect(patched).toContain(
        'import com.margelo.nitro.nitroui.core.NitroUiSizing'
      );
      expect(patched).toContain('NitroUiSizing.bind(getName(), newState)');
      // Binding before the props are applied would be useless; it must be after
      // the generated state updater.
      expect(patched.indexOf('NitroUiSizing.bind(')).toBeGreaterThan(
        patched.indexOf('StateUpdater.updateViewProps(')
      );
    });
  });

  it('is idempotent on all four files', () => {
    withFixture('sizing', (root) => {
      expect(runPatch(root).status).toBe(0);
      const once = SIZED.map((f) => readFileSync(join(root, f), 'utf8'));
      const second = runPatch(root);
      expect(second.status).toBe(0);
      expect(second.stdout).toContain(
        `already-patched ${HPP.split('/').pop()}`
      );
      SIZED.forEach((f, i) =>
        expect(readFileSync(join(root, f), 'utf8')).toBe(once[i])
      );
    });
  });

  it('fails when nitrogen stops using the shadow node template', () => {
    withFixture('sizing-changed-shape', (root) => {
      const result = runPatch(root);
      expect(result.status).toBe(1);
      expect(result.stderr).toContain(
        'HybridNitroUiSwitchShadowNode alias not found'
      );
      for (const header of HEADERS) {
        expect(readFileSync(join(root, header), 'utf8')).not.toContain(
          'NitroUiIntrinsic'
        );
      }
    });
  });

  it('refuses to add updateState: when nitrogen already generates it', () => {
    // Objective-C++ accepts two `updateState:oldState:` implementations in one
    // @implementation, and which one wins is a link-order detail.
    withFixture('sizing', (root) => {
      const path = join(root, MM);
      const source = readFileSync(path, 'utf8');
      writeFileSync(
        path,
        source.replace(
          '@end',
          [
            '- (void)updateState:(const facebook::react::State::Shared &)state',
            '           oldState:(const facebook::react::State::Shared &)oldState {',
            '  [super updateState:state oldState:oldState];',
            '}',
            '@end',
          ].join('\n')
        )
      );
      const result = runPatch(root);
      expect(result.status).toBe(1);
      expect(result.stderr).toContain('already defines updateState:oldState:');
      expect(readFileSync(path, 'utf8')).not.toContain(
        'NitroUiSizingEngine::shared().bind('
      );
    });
  });

  it('refuses to bind twice when the Kotlin hook is already generated', () => {
    withFixture('sizing', (root) => {
      const path = join(root, KT);
      const source = readFileSync(path, 'utf8');
      writeFileSync(
        path,
        source.replace(
          'HybridNitroUiSwitchStateUpdater.updateViewProps(hybridView, newState, oldState)',
          [
            'NitroUiSizing.bind(getName(), newState)',
            'HybridNitroUiSwitchStateUpdater.updateViewProps(hybridView, newState, oldState)',
          ].join('\n')
        )
      );
      const result = runPatch(root);
      expect(result.status).toBe(1);
      expect(result.stderr).toContain('already calls NitroUiSizing.bind()');
      expect(readFileSync(path, 'utf8')).not.toContain(MARKER);
    });
  });

  it('fails when the config lists a view that is not generated', () => {
    withFixture('sizing-missing-view', (root) => {
      const result = runPatch(root);
      expect(result.status).toBe(1);
      expect(result.stderr).toContain('is the view generated?');
    });
  });

  it('fails on a policy it does not know', () => {
    withFixture('sizing', (root) => {
      writeFileSync(
        join(root, 'nitro-ui.sizing.json'),
        JSON.stringify({ HybridNitroUiSwitch: 'heightForWidth' })
      );
      const result = runPatch(root);
      expect(result.status).toBe(1);
      expect(result.stderr).toContain('heightForWidth');
      expect(readFileSync(join(root, HPP), 'utf8')).not.toContain(
        'NitroUiIntrinsic'
      );
    });
  });

  it('leaves sized-looking views alone without the config', () => {
    withFixture('sizing', (root) => {
      rmSync(join(root, 'nitro-ui.sizing.json'));
      const before = SIZED.map((f) => readFileSync(join(root, f), 'utf8'));
      expect(runPatch(root).status).toBe(0);
      SIZED.forEach((f, i) =>
        expect(readFileSync(join(root, f), 'utf8')).toBe(before[i])
      );
    });
  });
});

describe('patch-nitrogen: content children (G14)', () => {
  const MM = mmPath('HybridNitroUiBottomSheet');

  it('mounts the children into the content view, inside the @implementation', () => {
    withContentViewTree(generated(), (root) => {
      const result = runPatch(root);
      expect(result.status).toBe(0);
      const code = readFileSync(join(root, MM), 'utf8');
      expect(code).toContain('- (void)mountChildComponentView:');
      expect(code).toContain(
        '[content insertSubview:childComponentView atIndex:index];'
      );
      expect(code).toContain('- (void)unmountChildComponentView:');
      expect(code).toContain('[childComponentView removeFromSuperview];');
      // A `Form` hands a row from its holding view into a list cell, so Fabric can unmount a
      // child that no longer lives in the content view; forwarding that to `super` would
      // detach the row from the cell that is drawing it.
      expect(code).not.toContain('childComponentView.superview != content');
      expect(code.indexOf('mountChildComponentView')).toBeLessThan(
        code.lastIndexOf('@end')
      );
    });
  });

  it('is idempotent', () => {
    withContentViewTree(generated(), (root) => {
      runPatch(root);
      const once = readFileSync(join(root, MM), 'utf8');
      const again = runPatch(root);
      expect(again.status).toBe(0);
      expect(again.stdout).toContain(
        'already-patched HybridNitroUiBottomSheetComponent.mm'
      );
      expect(readFileSync(join(root, MM), 'utf8')).toBe(once);
    });
  });

  it('fails when the view is no longer the content view, or nitrogen generates the override', () => {
    withContentViewTree(
      generated().replace('[self setContentView:view];', ''),
      (root) => {
        const result = runPatch(root);
        expect(result.status).toBe(1);
        expect(result.stderr).toContain('setContentView');
      }
    );
    withContentViewTree(
      generated().replace(
        '@end',
        '- (void)mountChildComponentView:(UIView *)v index:(NSInteger)i {}\n@end'
      ),
      (root) => {
        const result = runPatch(root);
        expect(result.status).toBe(1);
        expect(result.stderr).toContain('dropped rather than duplicated');
      }
    );
  });

  it('fails for a listed view nitrogen did not generate, or did not declare', () => {
    withContentViewTree(null, (root) => {
      const result = runPatch(root);
      expect(result.status).toBe(1);
      expect(result.stderr).toContain(
        'CONTENT_CHILDREN_VIEWS lists HybridNitroUiBottomSheet'
      );
      expect(result.stderr).toContain('is the view generated?');
    });
    withContentViewTree(
      generated(),
      (root) => {
        const result = runPatch(root);
        expect(result.status).toBe(1);
        expect(result.stderr).toContain(
          'CONTENT_CHILDREN_VIEWS lists HybridNitroUiBottomSheet, and nitrogen generated no NitroUiBottomSheet'
        );
      },
      { declare: false }
    );
  });

  it('asks nothing of a tree with no class manifest, as the sizing step asks nothing without its config', () => {
    withContentViewTree(generated(), (root) => {
      rmSync(join(root, CLASSES));
      const result = runPatch(root);
      expect(result.status).toBe(0);
      expect(readFileSync(join(root, MM), 'utf8')).not.toContain(
        '// nitro-ui: content children'
      );
    });
  });

  it('is applied to the BottomSheet the repo generates', () => {
    const mm = readFileSync(join(repoRoot, MM), 'utf8');
    expect(mm).toContain('// nitro-ui: content children');
    expect(mm).toContain(
      '[content insertSubview:childComponentView atIndex:index];'
    );
  });

  it('is applied to every view that mounts React Native children', () => {
    // Written out, not read back from the script: a check that asks the list
    // whether the list is right can only agree with it.
    const mountsReactNativeChildren = [
      'HybridNitroUiBottomSheet',
      'HybridNitroUiPopover',
      'HybridNitroUiForm',
      'HybridNitroUiFormSection',
    ];
    const listed = contentChildrenViews();
    expect(listed).toEqual(mountsReactNativeChildren);
    for (const view of mountsReactNativeChildren) {
      const mm = readFileSync(join(repoRoot, mmPath(view)), 'utf8');
      expect(`${view}: ${mm.includes('// nitro-ui: content children')}`).toBe(
        `${view}: true`
      );
    }
  });
});

describe('patch-nitrogen: scroll-corrected shadow node (G24)', () => {
  const HEADERS = headersOf('HybridNitroUiForm');
  const [HPP] = HEADERS;

  /** A tree holding the Form's generated header, the same on both platforms. */
  function withFormTree(hpp, fn) {
    return withContentViewTree(generated(), (root) => {
      if (hpp != null) {
        for (const header of HEADERS) writeFileSync(join(root, header), hpp);
      }
      return fn(root);
    });
  }

  it.each([
    ['Apple', 0],
    ['Android', 1],
  ])(
    "repoints the shadow node and keeps nitrogen's state (%s)",
    (_platform, index) => {
      withFormTree(null, (root) => {
        const result = runPatch(root);
        expect(result.status).toBe(0);
        const code = readFileSync(join(root, HEADERS[index]), 'utf8');
        expect(code).toContain(
          'using HybridNitroUiFormShadowNode =\n' +
            '      ::margelo::nitro::nitroui::ScrollShadowNode<' +
            'HybridNitroUiFormComponentName, HybridNitroUiFormProps, ' +
            'HybridNitroUiFormState>;'
        );
        expect(code).toContain('#include "NitroUiScrollShadow.hpp"');
        // The Form is not self-sizing: this node is built *on* the generated state, and the
        // descriptor keeps pointing at the alias. Losing either is a Form that cannot mount.
        expect(code).toContain(
          'using HybridNitroUiFormState = nitro::ViewPropsHolderState<HybridNitroUiFormProps>;'
        );
        expect(code).toContain(
          'using HybridNitroUiFormComponentDescriptor = nitro::ViewComponentDescriptor<HybridNitroUiFormShadowNode>;'
        );
        expect(code).not.toContain('react::ConcreteViewShadowNode<');
      });
    }
  );

  it('is idempotent', () => {
    withFormTree(null, (root) => {
      expect(runPatch(root).status).toBe(0);
      const once = readFileSync(join(root, HPP), 'utf8');
      const again = runPatch(root);
      expect(again.status).toBe(0);
      expect(again.stdout).toContain(
        'already-patched HybridNitroUiFormComponent.hpp'
      );
      expect(readFileSync(join(root, HPP), 'utf8')).toBe(once);
    });
  });

  it('fails when nitrogen stops generating the shape it matches', () => {
    // A shadow node that lost its props, its emitter or its state would still compile and be
    // quietly wrong, so an unrecognised alias is a hard failure rather than a skip.
    for (const [broken, message] of [
      [
        'react::CustomShadowNode<HybridNitroUiFormComponentName>;',
        'ShadowNode alias',
      ],
      [
        'using HybridNitroUiFormShadowNode = react::ConcreteViewShadowNode<' +
          'HybridNitroUiFormComponentName, HybridNitroUiFormProps, ' +
          'react::ViewEventEmitter>;',
        'no HybridNitroUiFormState',
      ],
    ]) {
      withFormTree(
        generatedHeader('HybridNitroUiForm').replace(
          [
            '  using HybridNitroUiFormShadowNode = react::ConcreteViewShadowNode' +
              '<HybridNitroUiFormComponentName,',
            '                                                                    ' +
              'HybridNitroUiFormProps /* custom props */,',
            '                                                                    ' +
              'react::ViewEventEmitter /* default */,',
            '                                                                    ' +
              'HybridNitroUiFormState /* custom state */>;',
          ].join('\n'),
          `  ${broken}`
        ),
        (root) => {
          const result = runPatch(root);
          expect(result.status).toBe(1);
          expect(result.stderr).toContain(message);
          expect(readFileSync(join(root, HPP), 'utf8')).not.toContain(
            'NitroUiScrollShadow'
          );
        }
      );
    }
  });

  it('refuses a sized view, whose state this node does not carry', () => {
    withFormTree(
      generatedHeader('HybridNitroUiForm').replace(
        'nitro::ViewPropsHolderState<HybridNitroUiFormProps>',
        '::margelo::nitro::nitroui::IntrinsicViewState<HybridNitroUiFormProps>'
      ),
      (root) => {
        const result = runPatch(root);
        expect(result.status).toBe(1);
        expect(result.stderr).toContain('expected to be unsized');
      }
    );
  });

  it('fails for a listed view nitrogen did not generate, or did not declare', () => {
    withContentViewTree(generated(), (root) => {
      rmSync(join(root, HEADERS[1]));
      const result = runPatch(root);
      expect(result.status).toBe(1);
      expect(result.stderr).toContain(
        'SCROLL_SHADOW_VIEWS lists HybridNitroUiForm'
      );
      expect(result.stderr).toContain('is the view generated?');
    });
    withContentViewTree(
      generated(),
      (root) => {
        const result = runPatch(root);
        expect(result.status).toBe(1);
        expect(result.stderr).toContain(
          'SCROLL_SHADOW_VIEWS lists HybridNitroUiForm, and nitrogen generated no NitroUiForm'
        );
      },
      { declare: false }
    );
  });

  it('asks nothing of a tree with no class manifest', () => {
    withFormTree(null, (root) => {
      rmSync(join(root, CLASSES));
      const result = runPatch(root);
      expect(result.status).toBe(0);
      expect(readFileSync(join(root, HPP), 'utf8')).not.toContain(
        'NitroUiScrollShadow'
      );
    });
  });

  it('is applied to the Form the repo generates, on both platforms', () => {
    for (const header of HEADERS) {
      const hpp = readFileSync(join(repoRoot, header), 'utf8');
      expect(hpp).toContain('// nitro-ui: scroll-corrected shadow node');
      expect(hpp).toContain(
        '::margelo::nitro::nitroui::ScrollShadowNode<HybridNitroUiFormComponentName'
      );
    }
  });
});
