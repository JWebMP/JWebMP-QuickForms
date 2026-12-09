import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

const harness = await import(process.env.JWEBMP_BROWSER_HARNESS);
const { openFixture, assertCleanLoad, closeBrowser, installDependencies, readFixture } = harness;
const dir = process.env.PLUGIN_DIR;

test.after(closeBrowser);

// The generated component is Angular template-driven forms; the template is compiled in Chrome by Angular's JIT compiler,
// with the model declaration the generated component carries, so binding, validity and the submit guard run for real.
const DEPS = {
  '@angular/core': '^22.0.0', '@angular/common': '^22.0.0', '@angular/compiler': '^22.0.0', '@angular/forms': '^22.0.0',
  '@angular/platform-browser': '^22.0.0', rxjs: '^7.8.0', bootstrap: '^5.3.0', esbuild: '^0.28.0',
};

let bundlePromise;
async function bundle() {
  bundlePromise ??= (async () => {
    const nm = installDependencies(DEPS);
    const { build } = await import(pathToFileURL(path.join(nm, 'esbuild', 'lib', 'main.js')).href);
    const entry = path.join(path.dirname(nm), 'quickforms-entry.mjs');
    fs.writeFileSync(entry, `
import '@angular/compiler';
import { Component, provideZonelessChangeDetection } from '@angular/core';
import { bootstrapApplication } from '@angular/platform-browser';
import { FormsModule } from '@angular/forms';
import { NgIf, NgFor } from '@angular/common';
const { template, modelName, modelJson, noForms } = window.__quickforms;
class Root { constructor() { this[modelName] = JSON.parse(modelJson); window.__model = this[modelName]; } }
Component({ selector: 'app-root', imports: noForms ? [] : [FormsModule, NgIf, NgFor], template })(Root);
bootstrapApplication(Root, { providers: [provideZonelessChangeDetection()] }).then(() => { window.__ready = true; }, (e) => { window.__error = String(e); throw e; });
`);
    const out = await build({ entryPoints: [entry], bundle: true, write: false, format: 'iife', platform: 'browser', nodePaths: [nm], absWorkingDir: path.dirname(nm), logLevel: 'silent' });
    return out.outputFiles[0].text;
  })();
  return bundlePromise;
}

async function open(name, { objectModel } = {}) {
  const { html: template } = readFixture(dir, name);
  const { html: declaration } = readFixture(dir, name + '-model');
  const m = /^(\w+) = (\{[\s\S]*\});\s*$/.exec(declaration.trim());
  assert.ok(m, 'the model declaration must be "name = {...};" but was ' + declaration);
  const js = await bundle();
  const page = `<!doctype html><html><head><meta charset="utf-8"><link rel="icon" href="data:,"><link rel="stylesheet" href="/node_modules/bootstrap/dist/css/bootstrap.min.css"></head><body><app-root></app-root>
<script>window.__quickforms = ${JSON.stringify({ template, modelName: m[1], modelJson: objectModel ?? m[2] }).replace(/</g, '\\u003c')};</script><script src="/bundle.js"></script></body></html>`;
  const f = await openFixture(dir, name, {
    jwScript: false, baseOverride: { html: page, deps: DEPS },
    extraRoutes: { '/bundle.js': (req, res) => { res.writeHead(200, { 'content-type': 'text/javascript' }); res.end(js); return true; } },
  });
  await f.page.waitForFunction(() => window.__ready || window.__error, null, { timeout: 15000 });
  assert.equal(await f.page.evaluate(() => window.__error ?? null), null);
  await f.page.waitForSelector('#customerNg_fullName');
  await f.page.waitForFunction(() => document.querySelector('#customerNg_fullName').value !== '');
  return f;
}

const value = (f, id) => f.page.locator('#' + id).inputValue();
const messageText = (f, re) => f.page.waitForFunction((src) => new RegExp(src).test(document.querySelector('.text-danger')?.innerText ?? ''), re.source, { timeout: 5000 });
const submitDisabled = (f) => f.page.locator('button[type=submit]').isDisabled();

test('every annotated field is rendered as the right Bootstrap control with its object value', async () => {
  const f = await open('customer-form');
  try {
    assertCleanLoad(f);
    assert.equal(await value(f, 'customerNg_fullName'), 'Ann "The" Smith');
    assert.equal(await value(f, 'customerNg_age'), '42');
    assert.equal(await value(f, 'customerNg_creditLimit'), '10.5');
    assert.equal(await value(f, 'customerNg_tier'), 'PREMIUM_PLUS');
    assert.equal(await value(f, 'customerNg_birthDate'), '1980-01-02');
    assert.equal(await f.page.locator('#customerNg_newsletter').isChecked(), true);
    assert.equal(await f.page.locator('#customerNg_active').isChecked(), false);
    assert.deepEqual(await f.page.locator('#customerNg_alsoInterestedIn').evaluate((s) => [...s.selectedOptions].map((o) => o.label)), ['Basic']);
    assert.equal(await f.page.locator('#customerNg_reference').getAttribute('type'), 'hidden');
    assert.match(await f.page.locator('h5').innerText(), /Customer/);
    assert.equal(await f.page.locator('label[for=customerNg_fullName]').innerText(), 'Full Name');
    // the stylesheet is applied, i.e. these really are Bootstrap form controls
    assert.ok((await f.page.locator('#customerNg_fullName').evaluate((e) => getComputedStyle(e).borderTopWidth)) !== '0px');
  } finally { await f.close(); }
});

test('typing, toggling and selecting write back to the model object', async () => {
  const f = await open('customer-form');
  try {
    await f.page.fill('#customerNg_fullName', 'Bob Jones');
    await f.page.fill('#customerNg_age', '51');
    await f.page.check('#customerNg_active');
    await f.page.uncheck('#customerNg_newsletter');
    await f.page.selectOption('#customerNg_tier', 'BASIC');
    // Angular rewrites the value attribute of multi-select options ("0: BASIC"), so options are picked by label
    await f.page.selectOption('#customerNg_alsoInterestedIn', [{ label: 'Basic' }, { label: 'Premium Plus' }]);
    const model = await f.page.evaluate(() => JSON.parse(JSON.stringify(window.__model)));
    assert.equal(model.fullName, 'Bob Jones');
    assert.equal(model.age, 51);
    assert.equal(model.active, true);
    assert.equal(model.newsletter, false);
    assert.equal(model.tier, 'BASIC');
    assert.deepEqual(model.alsoInterestedIn.sort(), ['BASIC', 'PREMIUM_PLUS']);
  } finally { await f.close(); }
});

test('constraints are enforced: required, length, number range, email, and the submit guard follows validity', async () => {
  const f = await open('customer-form');
  try {
    // email is required and empty in the sample object, so the form starts invalid
    assert.equal(await submitDisabled(f), true, 'invalid form must not be submittable');
    await f.page.fill('#customerNg_email', 'not-an-email');
    assert.equal(await submitDisabled(f), true, 'a malformed email keeps the guard on');
    await f.page.fill('#customerNg_email', 'ann@example.com');
    assert.equal(await submitDisabled(f), false, 'every constraint satisfied');

    // length constraint with its message (@ErrorMessages)
    await f.page.fill('#customerNg_fullName', 'A');
    await f.page.locator('#customerNg_fullName').blur();
    assert.equal(await submitDisabled(f), true);
    await messageText(f, /not long enough/);
    await f.page.fill('#customerNg_fullName', '');
    await f.page.locator('#customerNg_fullName').blur();
    await messageText(f, /required/);
    await f.page.fill('#customerNg_fullName', 'Ann Smith');
    await f.page.waitForFunction(() => document.querySelectorAll('.text-danger').length === 0, null, { timeout: 5000 });

    // number range from the annotation
    await f.page.fill('#customerNg_age', '121');
    assert.equal(await submitDisabled(f), true, 'above the maximum of 120');
    await f.page.fill('#customerNg_age', '-1');
    assert.equal(await submitDisabled(f), true, 'below the minimum of 0');
    await f.page.fill('#customerNg_age', '30');
    assert.equal(await submitDisabled(f), false);
  } finally { await f.close(); }
});

test('reset restores a pristine form', async () => {
  const f = await open('customer-form');
  try {
    await f.page.fill('#customerNg_email', 'ann@example.com');
    await f.page.click('button[type=reset]');
    await f.page.waitForFunction(() => document.querySelector('#customerNg_email').value === '');
    await f.page.waitForFunction(() => document.querySelector('button[type=submit]').disabled, null, { timeout: 5000 });
    assert.equal(await submitDisabled(f), true);
  } finally { await f.close(); }
});

test('the read-only override locks every text control and disables the checkables, keeping the values', async () => {
  const f = await open('customer-form-readonly');
  try {
    assertCleanLoad(f);
    assert.equal(await f.page.locator('#customerNg_fullName').getAttribute('readonly'), '');
    assert.equal(await f.page.locator('#customerNg_newsletter').isDisabled(), true);
    assert.equal(await f.page.locator('#customerNg_tier').isDisabled(), true);
    assert.equal(await value(f, 'customerNg_fullName'), 'Ann "The" Smith');
    // a readonly input ignores typing
    await f.page.locator('#customerNg_fullName').click();
    await f.page.keyboard.type('xyz');
    assert.equal(await value(f, 'customerNg_fullName'), 'Ann "The" Smith');
  } finally { await f.close(); }
});

test('without FormsModule the template fails loudly (regression guard)', async () => {
  const { html: template } = readFixture(dir, 'customer-form');
  const js = await bundle();
  const page = `<!doctype html><head><link rel="icon" href="data:,"></head><body><app-root></app-root><script>window.__quickforms = ${JSON.stringify({ template, modelName: 'customerForm', modelJson: '{}', noForms: true }).replace(/</g, '\\u003c')};</script><script src="/bundle.js"></script></body>`;
  const f = await openFixture(dir, 'customer-form', {
    jwScript: false, baseOverride: { html: page, deps: DEPS },
    extraRoutes: { '/bundle.js': (req, res) => { res.writeHead(200, { 'content-type': 'text/javascript' }); res.end(js); return true; } },
  });
  try {
    await f.page.waitForFunction(() => window.__ready || window.__error, null, { timeout: 15000 }).catch(() => {});
    assert.ok(f.pageErrors.length > 0 || f.consoleErrors.length > 0 || (await f.page.evaluate(() => window.__error)), 'a template that cannot bind ngModel must surface an error');
  } finally { await f.close(); }
});
