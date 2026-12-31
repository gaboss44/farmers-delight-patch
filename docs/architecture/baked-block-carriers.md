# Baked vanilla block-carrier audit

## Scope and registration coverage

`RegUtilsMixin.onBlockRegistered` is injected at the shared Farmer's Delight `RegUtils.regBlock` registration point. It installs the existing Polymer block overlay, FactoryTools element-holder overlay, adds the source block to `BlockStateModelManager`, and queues it in `ClientBlockModelCarrierRegistry`.

The registry scans every possible source `BlockState` after server registry bootstrap. A state receives a baked carrier only when FactoryTools returns at least one model layer and Polymer can reserve a compatible vanilla state. A state with no parsed model, or no compatible free carrier, remains on that adapter's configured vanilla analogue. That is deliberate fail-closed behavior.

The carrier registry extracts model layers from FactoryTools' baked model registry, resolves the `ITEM_MODEL` identifiers, preserves rotations/UV lock and weighted layers, converts them to `PolymerBlockModel`, and submits the combined layers as a `MultiPolymerBlockModel` through `PolymerBlockResourceUtils.requestBlock`.

## Registered Farmer's Delight block families

| Farmer's Delight family / adapter | Carrier family | Special handling |
|---|---|---|
| Full-cube blocks / full-cube workstation states | `FULL_BLOCK` family | Only full-shape source states are considered for opaque full-cube carriers. Stove also retains its model/content adapter and full-cube vanilla fallback. |
| Collisionless plants and sprouts, including wild tomatoes | `PLANT`, `BIOME_PLANT`, `PROPAGULE` families | Baked carrier preserves model and stage/age variants where registered. Static items may use placement prediction when the chosen carrier has no world-context properties. |
| Rope and vine-like blocks | `VINES` | Uses the corresponding vanilla vine pool, not a full opaque state. |
| Rice and water-dependent plants | `KELP`, `PLANT`, waterlogged partial families | Waterlogging comes from the placed world state; it is not hard-coded into the item component. |
| Cutting board and skillet | Trapdoor / waterlogged partial families | Their existing FactoryTools model adapters remain for dynamic content; the reserved baked carrier supplies the base state model. |
| Stove | Full-cube family | Keeps the StoveModel / block-entity content path. A full-cube carrier preserves its outline/collision class. |
| Cross-collision fence/pane-like blocks | Bars / gates / waterlogged partial families | Model state varies with connection bits; the server's state update remains authoritative for connected directions. |
| Fence gates | Directional gate pool | Facing, open and in-wall values are not fixed into an item component. |
| Canvas signs, wall signs and hanging variants | Actual vanilla spruce sign states | No PLANT/VINES/TRIPWIRE carrier is reserved. Physical outline, collision and mining come from the corresponding vanilla spruce sign family. Non-native block entities map to vanilla sign/hanging-sign types; a pack-only CanvasSignModel display uses the original color-specific Farmer's Delight item model for the canvas face. |
| Canvas rug and tatami mats | Bottom-trapdoor partial family | Model-only visual representation; their existing fallback remains outside pack profile. |
| Safety net | Top-trapdoor / partial family | Shape and collision must remain partial rather than using an opaque carrier. |
| Straw Bed | Dedicated vanilla bed pool | Reserved bed part and facing variants preserve the bed collision/outline class and native bed crack renderer. |
| Cooking Pot | Vanilla player-head pool | Uses Polymer's textured-head hook and a blank head/block-entity carrier; this remains a dedicated exception. |
| Feast and pie blocks | Vanilla cake physical state plus per-block model display | Keeps cake outline, collision and 0.5F hardness. The baked carrier is used for break particles, not as the physical world state. |

The eight cake-style source IDs registered by the adapter are `roast_chicken_block`, `stuffed_pumpkin_block`, `honey_glazed_ham_block`, `shepherds_pie_block`, `gleaming_salad_block`, `rice_roll_medley_block`, `sweet_berry_cheesecake` and `chocolate_pie`.

This is a registration-family audit, not a claim that every possible state always receives a carrier. Other mods can reserve entries from Polymer's shared pools first. The registry reports allocated state counts, unparsed source models, exhausted compatible pools and states whose mining behavior needs server authority.

## Carrier selection and mining behavior

Polymer exposes the shared reservation facade through `PolymerBlockResourceUtils`. The pinned public `requestBlock` overload accepts a `BlockModelType` and model, but does not expose the private pool's per-state `Predicate<BlockState>` selector. The patch therefore does not instantiate a second `BlockResourceCreator`, clone Polymer's pool arrays, use reflection, or write Polymer's private maps. Such a second allocator could select vanilla states already consumed by Polymer or another mod.

Candidate `BlockModelType` families are ranked only within the adapter's existing geometric family. A full opaque carrier is not offered to a partial source block. Candidate families compare representative outline fullness, collision emptiness and `canOcclude()` behavior before hardness ranking. If no compatible carrier can be reserved, the adapter falls back instead of weakening the culling invariant.

Within the compatible candidates, the registry prefers an equal destroy hardness. If there is no equal match, it prefers an equal-or-harder representative with the smallest difference; softer representatives receive a strong penalty. This avoids selecting a faster carrier when a slower/equal vanilla option exists. Polymer's allocator still chooses the concrete free state inside a requested pool, so the actual reserved state is checked after allocation.

The per-source-state comparison is cached at startup and checks:

- `BlockState.getDestroySpeed(fakeLevel, BlockPos.ZERO)`;
- `requiresCorrectToolForDrops()`;
- the vanilla `MINEABLE_WITH_AXE`, `MINEABLE_WITH_HOE`, `MINEABLE_WITH_PICKAXE` and `MINEABLE_WITH_SHOVEL` tags.

Pack-client mining uses ordinary client-predicted break stages when these source/carrier properties match. Only cached mismatches enable FactoryTools' server-authoritative crack stage. No hardness calculation, tag scan or carrier search runs per player, packet or tick. Haste, fatigue, tool enchantments, underwater state and airborne modifiers remain handled by Minecraft's normal per-player mining formula; the cached comparison only describes state-dependent carrier differences.

`StateCopyFactoryBlock` and `CookingPotFactoryBlock` use the same mismatch predicate rather than unconditionally switching every break to server mining. Straw Bed inherits the common predicate. Feast/pie needs separate runtime verification because its physical world carrier is a cake while its break-particle carrier is a separate baked model.

## CanvasSign: physical sign states and texture layer

CanvasSign blocks are not assigned a Polymer BlockModelType carrier. Their upstream classes extend vanilla StandingSignBlock, WallSignBlock, CeilingHangingSignBlock and WallHangingSignBlock, and their constructors copy the matching spruce sign properties. The patch therefore sends the matching minecraft:spruce_sign, spruce_wall_sign, spruce_hanging_sign or spruce_wall_hanging_sign state, preserving the actual vanilla sign outline, collision and destroy behavior rather than approximating it with sugar cane, weeping vines, tripwire or another partial pool state.

The source CanvasSignBlockEntity and HangingCanvasSignBlockEntity extend vanilla SignBlockEntity and HangingSignBlockEntity. For non-native clients, Polymer maps their update type to minecraft:sign or minecraft:hanging_sign, retaining the standard front/back SignText payload and vanilla sign interaction. Exact native clients keep their original Farmer's Delight block entity types and native renderer.

The pack/local-assets visual layer uses the existing Farmer's Delight item-model asset for each CanvasSign color. It is separate from the physical spruce sign state. CanvasSign items are sent as the matching vanilla spruce sign BlockItem and excluded from the generic fixed BLOCK_STATE placement-prediction path, so rotation, wall facing and hanging attachment remain calculated by vanilla placement logic. VANILLA clients see a standard spruce sign without Farmer's Delight item-model references.

CanvasSign blocks are skipped by ClientBlockModelCarrierRegistry and no longer consume PLANT, VINES or TRIPWIRE states. Their break-event state is the same vanilla sign state as their normal world state, so the vanilla sign carrier supplies the mining/crack behavior. This renderer overlay is independent of Straw Bed; the Straw Bed implementation and pool allocation are unchanged.

## Face culling and neighboring blocks

Pool ranking preserves the source adapter's full/partial and waterlogged family. Fallback candidates are filtered by representative outline fullness, collision emptiness and `canOcclude()`. In particular:

- A full-cube FD source can use a full opaque carrier.
- A partial or collisionless FD source stays in a compatible partial family.
- A partial FD model is never moved into a full opaque carrier simply because its preferred pool is exhausted.
- A waterlogged source stays in a waterlogged-compatible family where Polymer provides one.

This is essential because vanilla's baked chunk renderer culls faces based on the carrier block state's occlusion behavior, not on the resource-pack model's visible silhouette. A full opaque carrier for a partial FD model could hide the faces of adjacent stone, dirt or other blocks. The registry prefers safe fallback over a visually wrong culling shape.

## Predictive item placement

For a `POLYMER_PACK` client only, a simple FD block item can expose the reserved carrier's vanilla `BlockItem` as its client-side item. `PolyBaseItem` adds vanilla `DataComponents.BLOCK_STATE` using `BlockItemStateProperties` for the carrier's fixed state properties. This gives vanilla's ordinary `BlockItem` placement prediction the same already-reserved baked carrier model, without a custom payload, new client mixin, second resource pack or extra synchronization.

The item path is intentionally limited to carrier states without properties that must be computed from placement context. Direction, axis, rotation, half/part, hinge, slab type, neighbor connections, support distance, leaf persistence, waterlogging, bed occupancy, open/in-wall and similar contextual states are excluded. Such items retain the existing safe vanilla analogue so vanilla placement logic can calculate orientation/connections/fluid state normally; the authoritative server block update then delivers the correct mapped baked carrier.

Age/stage and redstone-like state properties are not automatically considered placement context. They can be copied when they describe a static variant of an otherwise context-independent carrier. Feast/pie, bed and cooking-pot items remain specialized exceptions.

## Break particles and special cases

For ordinary baked carriers, the Polymer break-event state resolves to the same mapped carrier that renders the block. The vanilla destruction packet therefore refers to the same block model/texture used for the visible pack representation.

- Straw Bed uses the reserved bed model for both its world state and break-event state.
- Cooking Pot uses the dedicated textured player-head carrier and Polymer's head update hook.
- Feast/pie blocks retain a vanilla cake world state so outline, collision and the 0.5F destroy speed stay cake-native. Their separate baked carrier is used for pack-profile destruction particles; normal vanilla cake/candle-cake models are never replaced globally.
- Blocks whose adapters contain dynamic displays or block-entity contents keep those focused FactoryTools elements. Static baked geometry does not need an additional virtual display when the reserved carrier can represent it directly.

The visible cake display and mining crack overlay need an in-game check: the cake is the physical block state but the meal model is a separate display. Verify that the crack overlay is visually coherent and does not double with a server-side stage for the particle-only carrier.

## Compatibility boundaries

- Use FactoryTools' registered baked models and Polymer's public shared resource-pack/state reservation APIs.
- Do not create a private/copy allocator, reflect into Polymer, mutate its pool maps or overwrite global vanilla blockstate files.
- Do not add another capability handshake. The visual profile is already resolved during CONFIGURATION and attached to the play connection by the previous implementation.
- Do not call `PolymerUtils.reloadLevel()` during normal joining or initial block placement. The pre-resolved profile selects the representation before the first chunks/blocks are sent.
- Keep the CONFIGURATION negotiation and the ServerGamePacketListenerImpl profile session unchanged.

## Manual integration checks still required

Test with a dedicated server and at least two concurrent vanilla clients with different profiles:

1. A simple plant block item: inspect the outgoing `minecraft:block_state` component and verify the client predicts the baked model on the initial placement frame.
2. A directional sign/bed/gate, a connected fence/pane, and a waterlogged block: verify their item component does not force static facing, connections or water state; ensure the first authoritative block update selects the correct model.
3. Place partial FD blocks next to opaque blocks on all four sides; verify no adjacent stone/dirt face disappears or becomes transparent.
4. Mine blocks whose carriers have matching and mismatching hardness/tool tags, with multiple tools and potion/mining conditions. Verify one coherent crack overlay and correct server authority.
5. Verify break-particle texture matches the baked model, including fence/pane and waterlogged states.
6. Test Straw Bed head/foot, Cooking Pot, all eight cake/feast IDs, cutting-board/skillet/stove contents, chunk unload/reload and reconnect.
7. Repeat with pack declined and with a matching native-assets companion client. Neither path should receive an invalid modded state or an unnecessary initial chunk-view refresh.

A successful Gradle build validates API/Java compatibility only; the prediction, crack overlay, particle and culling behavior still require these live-client checks.