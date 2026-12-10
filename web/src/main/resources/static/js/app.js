'use strict';

// Plain JavaScript, no build step. All text is inserted with textContent to avoid XSS.

const money = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' });
const STATUS_LABEL = { UPLOADED: '대기 중', PROCESSING: '처리 중', COMPLETED: '완료', FAILED: '실패' };
const SECTIONS = [
  ['EARNING', '급여 (Earnings)'],
  ['TAX', '세금 (Taxes)'],
  ['PRE_TAX_DEDUCTION', '세전 공제 (Before-tax)'],
  ['POST_TAX_DEDUCTION', '세후 공제 (After-tax)'],
  ['EMPLOYER_BENEFIT', '고용주 부담 (Employer paid)'],
];
const CODE_LABEL = {
  FEDERAL_INCOME_TAX: '연방 소득세',
  SOCIAL_SECURITY: 'Social Security',
  MEDICARE: 'Medicare',
  STATE_INCOME_TAX: 'NY 주 소득세',
  LOCAL_INCOME_TAX: 'NYC 지방세',
  RETIREMENT_414H: '은퇴 기여금 414(h) · 주세 과세',
  DEFERRED_COMP_457: '457 Deferred Comp',
  HEALTH_INSURANCE: '건강보험',
  FLEX_SPENDING: 'Flex Spending',
  UNION_DUES: '노조비',
};

function csrfHeaders() {
  const token = document.querySelector('meta[name="_csrf"]')?.content;
  const header = document.querySelector('meta[name="_csrf_header"]')?.content;
  return token && header ? { [header]: token } : {};
}

async function api(path, options = {}) {
  const res = await fetch(path, {
    ...options,
    headers: { Accept: 'application/json', ...csrfHeaders(), ...(options.headers || {}) },
    credentials: 'same-origin',
  });
  if (res.status === 401 || res.redirected) {
    window.location.href = '/login';
    throw new Error('로그인이 필요합니다');
  }
  if (!res.ok) {
    let message = `요청 실패 (${res.status})`;
    try {
      const body = await res.json();
      if (body.detail || body.message) message = body.detail || body.message;
    } catch { /* not JSON */ }
    throw new Error(message);
  }
  return res.status === 204 ? null : res.json();
}

function el(tag, attrs = {}, ...children) {
  const node = document.createElement(tag);
  for (const [key, value] of Object.entries(attrs)) {
    if (key === 'class') node.className = value;
    else node.setAttribute(key, value);
  }
  for (const child of children) {
    node.append(child instanceof Node ? child : document.createTextNode(child ?? ''));
  }
  return node;
}

const fmt = (v) => (v === null || v === undefined ? '—' : money.format(Number(v)));
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

// ---------- list page ----------

async function loadList() {
  const rows = document.getElementById('paystub-rows');
  try {
    const items = await api('/api/paystubs');
    rows.replaceChildren();
    if (items.length === 0) {
      rows.append(el('tr', {}, el('td', { colspan: '5', class: 'muted' }, '아직 업로드한 명세서가 없습니다.')));
      return items;
    }
    for (const p of items) {
      const link = el('a', { href: `/paystubs/${p.id}` }, p.payDate ?? '(날짜 없음)');
      rows.append(el('tr', {},
        el('td', {}, link),
        el('td', {}, p.filename),
        el('td', {}, el('span', { class: `badge ${p.status.toLowerCase()}` }, STATUS_LABEL[p.status] ?? p.status)),
        el('td', { class: 'num' }, fmt(p.grossPay)),
        el('td', { class: 'num' }, fmt(p.netPay))));
    }
    return items;
  } catch (e) {
    rows.replaceChildren(el('tr', {}, el('td', { colspan: '5', class: 'error' }, e.message)));
    return [];
  }
}

async function waitForResult(id, statusEl) {
  for (let i = 0; i < 60; i++) {
    const detail = await api(`/api/paystubs/${id}`);
    statusEl.textContent = `상태: ${STATUS_LABEL[detail.status] ?? detail.status}`;
    if (detail.status === 'COMPLETED' || detail.status === 'FAILED') return detail;
    await sleep(2000);
  }
  return null;
}

function initIndex() {
  const form = document.getElementById('upload-form');
  const status = document.getElementById('upload-status');
  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const file = document.getElementById('file').files[0];
    if (!file) return;
    if (file.size > 5 * 1024 * 1024) {
      status.textContent = '5MB 이하 파일만 올릴 수 있습니다.';
      return;
    }
    const body = new FormData();
    body.append('file', file);
    form.querySelector('button').disabled = true;
    status.textContent = '업로드 중…';
    try {
      const accepted = await api('/api/paystubs', { method: 'POST', body });
      await loadList();
      const result = await waitForResult(accepted.id, status);
      await loadList();
      if (result?.status === 'COMPLETED') window.location.href = `/paystubs/${accepted.id}`;
      else if (result?.status === 'FAILED') status.textContent = `실패: ${result.error ?? '알 수 없는 오류'}`;
      else status.textContent = '처리가 오래 걸리고 있습니다. 잠시 후 목록을 새로고침해 주세요.';
    } catch (e) {
      status.textContent = e.message;
    } finally {
      form.reset();
      form.querySelector('button').disabled = false;
    }
  });
  loadList();
}

// ---------- detail page ----------

function tile(label, value) {
  return el('div', { class: 'tile' }, el('span', { class: 'muted' }, label), el('strong', {}, fmt(value)));
}

function renderSection(title, items) {
  const tbody = el('tbody');
  let currentSum = 0;
  let ytdSum = 0;
  for (const item of items) {
    currentSum += Number(item.current);
    ytdSum += Number(item.ytd);
    const label = CODE_LABEL[item.code];
    tbody.append(el('tr', {},
      el('td', {}, item.description, label ? el('div', { class: 'muted small' }, label) : ''),
      el('td', { class: 'num' }, fmt(item.current)),
      el('td', { class: 'num' }, fmt(item.ytd))));
  }
  tbody.append(el('tr', { class: 'total' },
    el('td', {}, '합계'), el('td', { class: 'num' }, fmt(currentSum)), el('td', { class: 'num' }, fmt(ytdSum))));
  return el('section', { class: 'card' },
    el('h3', {}, title),
    el('table', { class: 'data' },
      el('thead', {}, el('tr', {}, el('th', {}, '항목'), el('th', { class: 'num' }, '이번 기간'), el('th', { class: 'num' }, 'YTD'))),
      tbody));
}

async function initDetail() {
  const id = document.body.dataset.id;
  const statusEl = document.getElementById('status');
  let detail;
  try {
    detail = await api(`/api/paystubs/${id}`);
    if (detail.status === 'UPLOADED' || detail.status === 'PROCESSING') {
      detail = (await waitForResult(id, statusEl)) ?? detail;
    }
  } catch (e) {
    statusEl.textContent = e.message;
    statusEl.className = 'error';
    return;
  }

  document.getElementById('title').textContent = detail.filename;
  statusEl.textContent = `상태: ${STATUS_LABEL[detail.status] ?? detail.status}`;
  if (detail.status === 'FAILED') {
    statusEl.textContent += ` · ${detail.error ?? ''}`;
    statusEl.className = 'error';
  }

  const r = detail.result;
  if (r) {
    document.getElementById('period').textContent =
      `근무 기간 ${r.payBeginDate ?? '?'} ~ ${r.payEndDate ?? '?'} · 지급일 ${r.payDate ?? '?'}`;
    document.getElementById('summary').replaceChildren(
      tile('총급여', r.current.gross),
      tile('연방 과세 소득', r.current.fedTaxableGross),
      tile('세금 합계', r.current.totalTaxes),
      tile('공제 합계', r.current.totalDeductions),
      tile('실수령액', r.current.netPay),
      tile('YTD 실수령액', r.ytd.netPay));
    const v = document.getElementById('validation');
    v.textContent = r.validationOk ? '✓ 총급여 − 세금 − 공제 = 실수령액 확인됨' : `⚠ 검증 불일치: ${r.validationMessage}`;
    v.className = r.validationOk ? 'ok' : 'warning';

    const sections = document.getElementById('sections');
    for (const [category, title] of SECTIONS) {
      const items = r.items.filter((i) => i.category === category);
      if (items.length) sections.append(renderSection(title, items));
    }
  }

  document.getElementById('delete').addEventListener('click', async () => {
    if (!window.confirm('이 명세서와 파싱 결과를 삭제할까요? 되돌릴 수 없습니다.')) return;
    try {
      await api(`/api/paystubs/${id}`, { method: 'DELETE' });
      window.location.href = '/';
    } catch (e) {
      statusEl.textContent = e.message;
    }
  });
}

if (document.body.dataset.page === 'index') initIndex();
if (document.body.dataset.page === 'detail') initDetail();
