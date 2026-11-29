export const MIN_CUSTOM_BUDGET = 500000;

const CUSTOM_INTENTS = new Set(['custom', 'customBuild', 'customAlternatives']);
const LAYOUTS = new Set(['Fullsize', 'TKL', '96%', '75%', '65%', '60%', '40%']);
const validSwitchName = (name) => typeof name === 'string' && /^[a-z0-9 ]{1,50}$/.test(name);
const validBudget = (value) => (
  /^\d{6,12}$/.test(String(value ?? '')) && Number(value) >= MIN_CUSTOM_BUDGET
);
const validProductId = (id) => /^\d{1,16}$/.test(String(id)) && Number.isSafeInteger(Number(id)) && Number(id) > 0;

export function customDraftLink(message) {
  if (!CUSTOM_INTENTS.has(message.intent) || !message.context) return null;
  const { layout, switchName, quiet, budget } = message.context;
  const params = new URLSearchParams({ fromChat: '1' });
  if (LAYOUTS.has(layout)) params.set('layout', layout);
  if (validSwitchName(switchName)) params.set('switchName', switchName);
  if (quiet === true) params.set('quiet', '1');
  if (validBudget(budget)) params.set('budget', budget);
  if (message.intent === 'customAlternatives') params.set('preferencesOnly', '1');
  if (message.intent === 'customBuild') {
    const ids = message.products.map((product) => product.id).filter(validProductId).slice(0, 6);
    if (ids.length) params.set('parts', ids.join(','));
  }
  return '/customer/custom-requests?' + params.toString();
}

export function readCustomDraft(search) {
  const params = new URLSearchParams(search);
  if (params.get('fromChat') !== '1') return null;
  const layout = params.get('layout');
  const switchName = params.get('switchName');
  const budget = params.get('budget');
  const partIds = (params.get('parts') ?? '').split(',', 6).filter(validProductId).map(Number);
  return {
    layout: LAYOUTS.has(layout) ? layout : '',
    switchName: validSwitchName(switchName) ? switchName : '',
    quiet: params.get('quiet') === '1',
    budget: validBudget(budget) ? budget : '',
    preferencesOnly: params.get('preferencesOnly') === '1',
    partIds: new Set(partIds),
  };
}

export function draftNote(draft) {
  if (!draft) return '';
  return [
    draft.layout && 'Layout mong muốn: ' + draft.layout,
    draft.switchName && 'Switch mong muốn: ' + draft.switchName,
    draft.quiet && 'Ưu tiên gõ êm.',
  ].filter(Boolean).join('\n');
}

function matchesSwitch(part, requested) {
  if (!requested) return true;
  const name = part.name.toLowerCase().split(/[^a-z0-9]+/);
  return requested.trim().split(/\s+/).every((word) => name.includes(word));
}

export function draftParts(draft, kits) {
  if (draft.preferencesOnly) return {};
  const options = kits.filter((kit) => !draft.layout || kit.layout === draft.layout);
  const fromBot = (part) => draft.partIds.has(part.productId);
  const matchingSwitch = (part) => matchesSwitch(part, draft.switchName);
  const withRequestedSwitch = draft.switchName
    ? options.filter((kit) => kit.switches.some(matchingSwitch)) : [];
  const kit = options.find(({ kit }) => fromBot(kit))
    ?? (withRequestedSwitch.length === 1 ? withRequestedSwitch[0] : null)
    ?? (options.length === 1 ? options[0] : null);
  if (!kit) return {};
  const switches = kit.switches.filter(matchingSwitch);
  const selectedSwitch = switches.find(fromBot) ?? (draft.switchName && switches.length === 1 ? switches[0] : null);
  return {
    kitProductId: String(kit.kit.productId),
    switchProductId: selectedSwitch ? String(selectedSwitch.productId) : '',
    keycapProductId: String(kit.keycaps.find(fromBot)?.productId ?? ''),
    stabilizerProductId: String(kit.stabilizers.find(fromBot)?.productId ?? ''),
  };
}
