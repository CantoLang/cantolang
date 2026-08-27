/* Canto Compiler and Runtime Engine
 * 
 * ResolvedInstance.java
 *
 * Copyright (c) 2018-2026 by cantolang.org
 * All rights reserved.
 */

package canto.lang;

import java.util.*;

import canto.runtime.Log;


/**
 * An ResolvedInstance is an Instantiation with a fixed resolution context.
 */
public class ResolvedInstance extends Instantiation implements Value {
    private static final Log LOG = Log.getLogger(ResolvedInstance.class);

    private Context resolutionContext;
    private boolean localScope = false;
    private Object data;
    private Definition def;

    
    public static ConstructionList resolveArguments(ConstructionList args, Context context) {
        if (args == null || args.size() == 0) {
            return args;
        }
        ConstructionList resolvedArgs = args;
        Context sharedContext = context;
        for (int i = 0; i < args.size(); i++) {
            Construction arg = args.get(i);
            if (arg instanceof Instantiation && !(arg instanceof ResolvedInstance)) {
                Instantiation argInstance = ((Instantiation) arg).getUltimateInstance(sharedContext);
                if (resolvedArgs == args) {
                    resolvedArgs = new ConstructionList(args);
                    sharedContext = context.clone(false);
                }
                ResolvedInstance ri = (argInstance instanceof ResolvedInstance ? (ResolvedInstance) argInstance : new ResolvedInstance(argInstance, sharedContext, true));
                resolvedArgs.set(i, ri);
            } else if (arg instanceof Expression) {
                arg = ((Expression) arg).resolveExpression(sharedContext);
                resolvedArgs.set(i,  arg);
            }
        }
        
        return resolvedArgs;
    }
    
    public static ConstructionList instantiateArguments(ConstructionList args, Context context) {
        if (args == null || args.size() == 0) {
            return args;
        }
        ConstructionList resolvedArgs = args;
        for (int i = 0; i < args.size(); i++) {
            Construction arg = args.get(i);
            if (arg instanceof Instantiation) {
                Instantiation argInstance = (Instantiation) arg;
                if (resolvedArgs == args) {
                    resolvedArgs = new ConstructionList(args);
                }
                Object data = argInstance.generateData(context, null);
                resolvedArgs.set(i, new PrimitiveValue(data));
            }
        }
        
        return resolvedArgs;
    } 

    
    public ResolvedInstance(Definition def, Context context, ConstructionList args, IndexList indexes) {
        super(def, args, indexes);

        if (def instanceof BoundDefinition) {
            resolutionContext = ((BoundDefinition) def).getBoundContext();
        } else if (!def.isIdentity()) {
            Scope scope = context.peek();
            if (!def.equals(scope.def) || (args != null && !args.equals(scope.args))) {
                if (args != null && args.isDynamic()) {
                    args = instantiateArguments(args, context);
                    setArguments(args);
                }
                ParameterList params = def.getParamsForArgs(args, context);
                try {
                    context.push(def, params, args, false);
                    resolutionContext = context.clone(false);
                } finally {
                    context.pop();
                }
            } else {
                resolutionContext = context.clone(false);
            }
        } else {
            resolutionContext = context.clone(false);
        }
        data = null;
        this.def = def;
        Definition owner = context.getDefiningDef();
        if (owner.equals(def)){
            owner = owner.getOwner();
        }
        setOwner(owner);
    }


    public ResolvedInstance(Instantiation instance, Context context, boolean shared, boolean localScope) {
        this(instance, context, shared);
        this.localScope = localScope;
    }
        
    public ResolvedInstance(Instantiation instance, Context context, boolean shared) {
        super();

        // make a writeable clone unless shared flag is true
        resolutionContext = shared ? context : context.clone(false);
        data = null;
        def = null;

        owner = instance.owner;
        parent = instance.parent;
        children = instance.children;
        is_dynamic = instance.is_dynamic;
        is_static = instance.is_static;
        localDef = instance.localDef;
        explicitDef = instance.explicitDef;
        classDef = instance.classDef;
        externalDef = instance.externalDef;
        isParam = instance.isParam;
        isParamChild = instance.isParamChild;
        kind = instance.kind;
        reference = instance.reference;
        trailingDelimiter = instance.trailingDelimiter;

        Context sharedContext = resolutionContext;
        args = instance.args;
//        if (args != null && args.size() > 0) {
//            int numArgs = args.size();
//            ConstructionList resolvedArgs = new ConstructionList(Context.newArrayList(numArgs, Construction.class));
//            try {
//                for (int i = 0; i < numArgs; i++) {
//                    Construction arg = args.get(i);
//
//                    // see if we need to resolve the argument
//                    if (arg instanceof Instantiation) {
//                        Instantiation argInstance = (Instantiation) arg;
//                        if (!argInstance.isParameterKind()) {
//                            if (sharedContext == null) {
//                                sharedContext = context.clone(false);
//                            }
//                            arg = new ResolvedInstance(argInstance, sharedContext, false);
//                        }
//                    
//                    } else if (arg instanceof ValueGenerator) {
//                        arg = (Construction) ((ValueGenerator) arg).getValue(context);
//                    }
//                    resolvedArgs.add(arg);
//                }
//                args = resolvedArgs;
//
//            } catch (Throwable t) {
//                String message = "Problem resolving arguments: " + t.toString();
//                log(message);
//            }
//        }

        indexes = instance.indexes;
        if (indexes != null && indexes.size() > 0) {
            int numIndexes = indexes.size();
            IndexList resolvedIndexes = new IndexList(numIndexes);
            try {
                for (int i = 0; i < numIndexes; i++) {
                    Index index = indexes.get(i);

                    CantoNode child = index.getChild(0);
                    // see if we need to resolve the argument
                    if (child instanceof ResolvedInstance) {
                        ; // nothing to do; already resolved
                    } else if (child instanceof Instantiation) {
                        if (sharedContext == null) {
                            sharedContext = context.clone(false);
                        }
                        child = new ResolvedInstance((Instantiation) child, sharedContext, true);
                    } else if (child instanceof Expression) {
                        if (sharedContext == null) {
                            sharedContext = context.clone(false);
                        }
                        child = ((Expression) child).resolveExpression(sharedContext);
                    } else if (child instanceof ValueGenerator) {
                        child = (CantoNode) ((ValueGenerator) child).getValue(resolutionContext);
                    }
                    index = (Index) index.clone();
                    index.setChild(0, (CantoNode) child);
                    resolvedIndexes.add(index);
                }
                indexes = resolvedIndexes;

            } catch (Throwable t) {
                String message = "Problem resolving indexes: " + t.toString();
                LOG.error(message);
            }
        }
    }

    public Context getResolutionContext() {
        //resolutionContext.validateSize();
        return resolutionContext;
    }

    @Override
    public Object getData(Context context) throws Redirection {
        //resolutionContext.validateSize();
        return super.getData(resolutionContext, getDefinition(context));
    }

    @Override
    public Object generateData(Context context, Definition def) {
        if (def == null) {
            def = getDefinition();
            if (def == null) {
                return null;
            }
        }
        return instantiate(context, def);
//        return super.generateData(resolutionContext, def);
    }

    @Override
    public List<Construction> generateConstructions(Context context) throws Redirection {
        //resolutionContext.validateSize();
        return super.generateConstructions(resolutionContext);
    }

    @Override
    public Definition getDefinition(Context context) {
        //resolutionContext.validateSize();
        if (def == null) {
            return super.getDefinition(resolutionContext, null, localScope);
        } else {
            return def;
        }
    }

    @Override
    public Type getType(Context context, boolean generate) {
        return super.getType(resolutionContext, generate);
    }

    @Override
    public Object instantiate(Context context, Definition definition, ConstructionList args, IndexList indexes) throws Redirection {
        //resolutionContext.validateSize();
        Object data = null;
        int numPushes = 0;
        try {
            numPushes = resolutionContext.pushParts(this);
            data = super.instantiate(resolutionContext, definition, args, indexes);
        } finally {
            while (numPushes-- > 0) {
                resolutionContext.pop();
            }
        }
        return data;
    }

    //
    // Following are overloaded versions of the above with no context parameter
    //
    public Object generateData() {
        //resolutionContext.validateSize();
        data = super.generateData(resolutionContext, null);
        return data;
    }

    public List<Construction> generateConstructions() {
        //resolutionContext.validateSize();
        return super.generateConstructions(resolutionContext);
    }

    public Definition getDefinition() {
        //resolutionContext.validateSize();
        if (def == null) {
            def = super.getDefinition(resolutionContext, null, localScope);
        }
        return def;
    }

    public Type getType() {
        return super.getType(resolutionContext, false);
    }

    // Get data without a context
    public String getString() {
        try {
            return getString(resolutionContext);
        } catch (Redirection r) {
            r.printStackTrace();
            return "";
        }
    }

    public boolean getBoolean() {
        return getBoolean(resolutionContext);
    }

    public byte getByte() {
        return getByte(resolutionContext);
    }

    public char getChar() {
        return getChar(resolutionContext);
    }

    public int getInt() {
        return getInt(resolutionContext);
    }

    public long getLong() {
        return getLong(resolutionContext);
    }

    public double getDouble() {
        return getDouble(resolutionContext);
    }

    @Override
    public Object getData() {
        if (data == null) {
            data = getData(resolutionContext);
        }
        return data;
    }

    public Class<?> getValueClass() {
        Object value = getData();
        return (value == null ? null : value.getClass());
    }
    
    @Override
    public boolean equals(Object obj) {
        if (obj != null && obj instanceof ResolvedInstance) {
            ResolvedInstance ri = (ResolvedInstance) obj;
            return (def.equals(ri.def) && resolutionContext.equals(ri.resolutionContext));
        }
        return false;
    }
    
    public String toString(String prefix) {
        return super.toString(prefix) + " (resolved)";
    }

    public String toString() {
        return super.toString() + " (resolved)";
    }

    public NameNode getNameNode() {
        if (reference instanceof NameNode) {
            return (NameNode) reference;
        } else {
            return new NameNode(reference.getName()); 
        }
    }
}
