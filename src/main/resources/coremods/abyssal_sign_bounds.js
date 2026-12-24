// Forge's provided coremod loader; no optional-provider class is loaded by this script.
function initializeCoreMod() {
    var ASMAPI = Java.type('net.minecraftforge.coremod.api.ASMAPI');
    var Opcodes = Java.type('org.objectweb.asm.Opcodes');
    var MethodInsnNode = Java.type('org.objectweb.asm.tree.MethodInsnNode');
    var owner = 'xbigellx/rbp/internal/physics/PhysicsHelper';
    var contextDesc = '(Lxbigellx/realisticphysics/internal/level/block/RPBlockContext;)Ljava/util/List;';
    var collisionDesc = '(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;';
    var wrapperDesc = '(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;';
    return {
        'abyssal_v12_sign_physics_bounds': {
            // Absent optional RBP means this class is never requested/transformed.
            // CLASS target lets us fail closed if a present provider changes its method signature.
            'target': {'type': 'CLASS', 'name': 'xbigellx.rbp.internal.physics.PhysicsHelper'},
            'transformer': function(node) {
                if (String(node.name) !== owner) throw new Error('Abyssal sign bounds: wrong target class');
                var method = null;
                var methods = 0;
                for (var i = 0; i < node.methods.size(); ++i) {
                    var candidate = node.methods.get(i);
                    if (String(candidate.name) === 'getBlockCollisionBounds') {
                        ++methods;
                        if (String(candidate.desc) === contextDesc) method = candidate;
                    }
                }
                if (methods !== 1 || method === null || (method.access & Opcodes.ACC_STATIC) !== 0)
                    throw new Error('Abyssal sign bounds: unexpected pinned target method signature/count');
                var collisionName = String(ASMAPI.mapMethod('m_60812_'));
                var call = null;
                var calls = 0;
                for (var insn = method.instructions.getFirst(); insn !== null; insn = insn.getNext()) {
                    if (insn.getOpcode() === Opcodes.INVOKEVIRTUAL
                            && String(insn.owner) === 'net/minecraft/world/level/block/state/BlockState'
                            && String(insn.name) === collisionName
                            && String(insn.desc) === collisionDesc && !insn.itf) {
                        ++calls;
                        call = insn;
                    }
                }
                if (calls !== 1) throw new Error('Abyssal sign bounds: expected exactly one pinned collision-shape call, got ' + calls);
                // Same receiver+arguments/result stack contract. All original branches,
                // definitions, extensions and callers remain byte-for-byte instructions.
                method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC,
                    'com/goodcontent/underwatercity/MetropolisSignPhysicsBounds', 'shapeForPhysics', wrapperDesc, false));
                return node;
            }
        }
    };
}
