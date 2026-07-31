/* Canto Compiler and Runtime Engine
 * 
 * ComplexType.java
 *
 * Copyright (c) 2018-2026 by cantolang.org
 * All rights reserved.
 */

package canto.lang;

import java.util.*;

import canto.runtime.Log;
import canto.util.EmptyList;
import canto.util.SingleItemList;

/**
* Base class for types.
*/

public class ComplexType extends AbstractType {
    private static final Log LOG = Log.getLogger(ComplexType.class);

    private List<Dim> dims = null;
    private ConstructionList args = null;

    private static List<CantoNode> extractNameNodes(String name) {
        String[] parts = name.split("\\.");
        List<CantoNode> nameNodes = Context.newArrayList(parts.length, CantoNode.class);
        for (String part : parts) {
            nameNodes.add(new NameNode(part));
        }
        return nameNodes;
    }
    
    public ComplexType() {
        super();
        setName(DefaultType.TYPE.getName());
        setChild(0, new NameNode(DefaultType.TYPE.getName()));
    }

    public ComplexType(NameNode typename) {
        super();
        String name = typename.getName();
        setChildren(extractNameNodes(name));
        setName(name);
        dims =  typename.getDims();
        args = typename.getArguments();
        if (args != null) {
            addChild(args);
        }
    }

    public ComplexType(Definition def, String typename) {
        super();
        setChildren(extractNameNodes(typename));
        setName(typename);
        setDefinition(def);
        dims = new EmptyList<Dim>();
        args = new ConstructionList(new EmptyList<Construction>());
        if (args != null) {
            addChild(args);
        }
    }

    public ComplexType(Definition def, String typename, List<Dim> dims, ConstructionList args) {
        super();
        this.dims = (dims == null ? new EmptyList<Dim>() : dims);
        this.args = (args == null ? new ConstructionList(new EmptyList<Construction>()) : args);

        setChildren(extractNameNodes(typename));
        setName(typename);
        setDefinition(def);

        if (args != null) {
            addChild(args);
        }
    }

    public ComplexType(Type baseType, List<Dim> additionalDims, ConstructionList args) {
        copyChildren((CantoNode) baseType);
        setName(baseType.getName());
        this.args = (args == null ? new ConstructionList(new EmptyList<Construction>()) : args);
        dims = baseType.getDims();
        if (dims == null) {
            dims = additionalDims;

        } else if (additionalDims != null) {
            dims = Context.newArrayList(dims);
            dims.addAll(additionalDims);
        }
        if (args != null) {
            addChild(args);
        }
    }

    /** Find the definition associated with this type.
     */
    @Override
    public int resolve() {
        if (getDefinition() != null) {
            return 0;
        }
        CantoNode parent = getParent();
        boolean allowCircular = (parent instanceof Expression);

        Definition owner = getOwner();
        while (owner != null) {
            owner = owner.getOwner();
            if (owner instanceof ComplexDefinition) {
                break;
            }
        }
        if (owner == null) {
            throw new NullPointerException("ComplexType '" + getName() + "' has no owner, cannot resolve");
        }

        ComplexDefinition container = (ComplexDefinition) owner;
        owner = getOwner();
 
        String checkName = this.getName();
        LOG.debug("Resolving type " + checkName + " in " + owner.getFullName() + "...");
        Definition def = null;
        while ((def == null || (def.equals(owner) && !allowCircular)) && container != null) {
            def = container.getExplicitChildDefinition(this);
           
            // if not found, check superdefinitions
            if (def == null || (def.equals(owner) && !allowCircular)) {
                NamedDefinition superdef = container.getSuperDefinition(null);
                while (superdef != null) {
                    def = superdef.getExplicitChildDefinition(this);
                    if (def != null && (!def.equals(owner) || allowCircular)) {
                        break;
                    }
                    superdef = superdef.getSuperDefinition(null);
                }
               
            }
            container = (ComplexDefinition) container.getOwner();
        }

        // avoid circular type definitions
        if (def != null && !allowCircular && owner.equals(def)) {
            def = null;
        }

        // if not found yet, look for explicit or external definition
        if (def == null) {
            DefinitionTable defTable = owner.getDefinitionTable();
            def = defTable.getDefinition(owner, this);
            // avoid circular type definitions
            if (def != null && !allowCircular && owner.equals(def)) {
                def = null;
            }
        }

        if (def != null) {
            setDefinition(def);
 
            if (def.getAccess() == Definition.Access.LOCAL) {
                LOG.debug("   ...type " + checkName + " refers to local definition " + def.getFullName());
            } else if (checkName.equals(def.getFullName())) {
                LOG.debug("   ...type " + checkName + " is an explicit definition reference");
            } else {
                LOG.debug("   ...type " + checkName + " refers to class definition " + def.getFullName());
            }
            return 0;

        } else {
            LOG.debug("   ...type " + checkName + " could not be resolved");
            return 1;
        }
    }

    public Value convert(Value val) {
        // TO DO: convert by calling the definition
        // with the passed type as a single parameter

        if (getNumChildren() == 1) {
            CantoNode node = getChild(0);
            if (node instanceof Type) {
                Type type = (Type) node;
                return type.convert(val);
            }
        }
        Definition def = getDefinition();
        if (def == null) {
            // type has no associated definition; nothing to convert against
            return val;
        }
        List<Construction> args = Context.newArrayList(1, Construction.class);
        args.add((Construction) val);
        Instantiation instance = new Instantiation(def, new ConstructionList(args), null);
        instance.setOwner(getOwner());
        return instance.getValue(new Context(def.getSite()));
    }

   
    public List<Dim> getDims() {
        if (dims == null) {
            int len = getNumChildren();
            int ix;
            CantoNode node = null;
            for (ix = 0; ix < len; ix++) {
                node = getChild(ix);
                if (node instanceof Dim) {
                    break;
                }
            }
            int num = len - ix;
            if (num == 0) {
                dims = new EmptyList<Dim>();
            } else if (num == 1) {
                dims = new SingleItemList<Dim>((Dim) node);
            } else {
                dims = Context.newArrayList(num, Dim.class);
                dims.add((Dim) node);
                for (++ix; ix < len; ix++) {
                    dims.add((Dim) getChild(ix));
                }
            }
        }
        return dims;
    }

    /** Returns the list of arguments associated with this name.
     */
    public ConstructionList getArguments() {
        return args;
    }

    public ConstructionList getArguments(Context context) {
        boolean isAny = false;
        if (args == null) {
            int len = getNumChildren();
            if (len > 0) {
                CantoNode node = getChild(len - 1);
                if (node instanceof ConstructionList) {
                    args = (ConstructionList) node;
                } else if (node instanceof Any) {
                    isAny = true;
                }
            }
            if (args == null) {
                args = new ConstructionList(new EmptyList<Construction>());
            }
        }
        if (isAny) {
            Scope scope = context.peek();
            Definition def = scope.superdef;
           
            // Don't resolve params to args if the supertype has already been pushed (this
            // may happen as a result of a call to pushSupers).
            //
            // This works for defs with one supertype, so either the def being instantiated
            // or the superdef is on top.  Not sure about cases where the superdef is
            // sandwiched in the middle of a def hierarchy with 3 or more levels.  Need
            // to test and find out.
           
            if (def != null && this.equals(def.getType())) {
                return scope.args;   
            }
           
            ParameterList params = context.peek().params;
            int len = (params == null ? 0 : params.size());
            ConstructionList argsFromParams = new ConstructionList(len);
            Definition owner = getOwner();
            for (DefParameter param: params) {
                Instantiation instance = new Instantiation(param.getNameNode(), owner);
                argsFromParams.add(instance);
            }
            return argsFromParams;
        }
        return args;
    }

    /** Returns the type, not including dimensions, represented by
     *  this complex type.
     */
    public Type getBaseType() {
        int len = getNumChildren();
        int n;
        for (n = 0; n < len; n++) {
            if (getChild(n) instanceof Dim) {
                break;
            }
        }
        if (n == 0) {
            return DefaultType.TYPE;
        } else if (n == 1) {
            CantoNode node = getChild(0);
            if (node instanceof Type) {
                return ((Type) node).getBaseType();
            } else if (len == 1) { // && (dims == null || dims.size() == 0)) {  // no dimensions
                Definition def = getDefinition();
                if (def != null) {
             	    if (def instanceof CollectionDefinition) {
                        return ((CollectionDefinition) def).getElementType();
                    } else {
                        Type st = def.getSuper();
                        if (st != null && st.isCollection()) {
                            return st.getBaseType();
                        }
                    }
                }
                return this;

            } else {
                ComplexType baseType = new ComplexType(new NameNode(getName()));
                baseType.setOwner(getOwner());
                baseType.resolve();
                return baseType;
            }
        } else if (len == n) { // && (dims == null || dims.size() == 0)) {  // no dimensions
            Definition def = getDefinition();
            if (def != null && def instanceof CollectionDefinition) {
                return ((CollectionDefinition) def).getElementType();
            } else {
                return this;
            }
        } else {
            ComplexType baseType = new ComplexType();
            baseType.copyChildren(this, 0, n);
            baseType.setOwner(getOwner());
            baseType.resolve();
            return baseType;
        }
    }

    public Class<?> getTypeClass(Context context) {
        Class<?> typeClass = null;
        Type baseType = getBaseType();
        if (baseType instanceof PrimitiveType) {
            typeClass = baseType.getTypeClass(context);
        } else {
            Definition def = getDefinition();
            if (def == null) {
                typeClass = String.class;
            } else {
                // if the definition is an alias, look for an external definition at the
                // end of the alias chain, and use that class as the type class
                
                if (def.isAlias() && context != null) {
                    int numPushes = 0;
                    try {
                        Definition aliasDef = def;
                        ConstructionList aliasArgs = args;
                        ParameterList aliasParams = def.getParamsForArgs(args, context);
                        while (aliasDef.isAlias()) {
                            context.push(aliasDef, aliasParams, aliasArgs, false);
                            numPushes++;
                            Instantiation aliasInstance = aliasDef.getAliasInstance();
                            aliasDef = aliasInstance.getDefinition(context);
                            if (aliasDef == null || aliasDef instanceof ExternalDefinition) {
                                break;
                            }
                            aliasArgs = aliasInstance.getArguments();   // aliasInstance.getUltimateInstance(context).getArguments();
                            aliasParams = aliasDef.getParamsForArgs(aliasArgs, context);
                        }
                        if (aliasDef != null && aliasDef instanceof ExternalDefinition) {
                            def = aliasDef;
                        }
                        
                    } catch (Throwable t) {
                        ;
                    } finally {
                        while (numPushes-- > 0) {
                            context.pop();
                        }
                    }
                }    
                if (def instanceof ExternalDefinition) {
                    typeClass = ((ExternalDefinition) def).getExternalClass(context);
                } else {
                    Type superType = def.getSuper();
                    if (superType != null) {
                        return superType.getTypeClass(context);
                    } else {
                        typeClass = String.class;
                    }
                }
            }
        }
        List<Dim> dims = getDims();
        if (dims.size() > 0) {
            String className;
            if (typeClass.isPrimitive() || typeClass.equals(String.class)) {
                className = "[Ljava.lang.Object;";
            } else if (Map.class.isAssignableFrom(typeClass)) {
        	    className = typeClass.getName();
            } else {
                 className = "[L" + typeClass.getName() + ';';
            }

            Iterator<Dim> it = dims.iterator();
            while (it.hasNext()) {
                Dim dim = it.next();
                if (dim.isTable()) {
                    if (it.hasNext()) {
                        className = "Ljava.util.Map;";
                    } else {
                        className = "java.util.Map";
                    }
                } else {
                    className = '[' + className;
                }
            }
            try {
                typeClass = Class.forName(className);
            } catch (ClassNotFoundException cnfe) {
                LOG.error("Unable to load class " + className);
                typeClass = (new Object[0]).getClass();
            }
        }
        return typeClass;
    }
}
