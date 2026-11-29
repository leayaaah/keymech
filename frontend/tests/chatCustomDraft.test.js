import assert from 'node:assert/strict';
import { test } from 'node:test';
import { customDraftLink, draftNote, draftParts, readCustomDraft } from '../src/utils/chatCustomDraft.js';

const kits = [{
  kit: { productId: 10 },
  layout: '75%',
  switches: [{ productId: 20, name: 'Cherry MX Red' }, { productId: 21, name: 'Gateron Yellow' }],
  keycaps: [{ productId: 30 }],
  stabilizers: [{ productId: 40 }],
}];

test('bot draft opens with current compatible parts, budget and preferences', () => {
  const path = customDraftLink({
    intent: 'customBuild',
    context: { layout: '75%', switchName: 'red', quiet: true, budget: 2500000 },
    products: [10, 20, 30, 40, 99].map((id) => ({ id })),
  });
  const draft = readCustomDraft(new URL(path, 'http://localhost').search);
  assert.equal(draft.budget, '2500000');
  assert.match(draftNote(draft), /75%.*\n.*red.*\n.*êm/);
  assert.deepEqual(draftParts(draft, kits), {
    kitProductId: '10', switchProductId: '20', keycapProductId: '30', stabilizerProductId: '40',
  });
});

test('changed catalog leaves the missing requested switch unselected', () => {
  const draft = readCustomDraft('?fromChat=1&layout=75%25&switchName=red&parts=10,20,90');
  const currentKits = [{ ...kits[0], switches: [kits[0].switches[1]] }];
  assert.equal(draftParts(draft, currentKits).switchProductId, '');
  assert.match(draftNote(draft), /red/);
});

test('ready-made alternatives and invalid budget do not become draft selections', () => {
  const path = customDraftLink({
    intent: 'customAlternatives', context: { layout: '75%', budget: 100000 }, products: [{ id: 10 }],
  });
  const draft = readCustomDraft(new URL(path, 'http://localhost').search);
  assert.equal(draft.budget, '');
  assert.equal(draft.partIds.size, 0);
  assert.deepEqual(draftParts(draft, kits), {});
});
