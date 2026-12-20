import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import org.jetbrains.kotlin.cli.jvm.compiler.*;
import org.jetbrains.kotlin.config.CompilerConfiguration;
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer;
import org.jetbrains.kotlin.com.intellij.psi.*;
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil;
import org.jetbrains.kotlin.lexer.KtTokens;
import org.jetbrains.kotlin.psi.*;

/** 读取生产源集的声明和位置。不会运行被索引的代码，也不加载工程插件。 */
class 接口提取 {
    static String text;
    static String encode(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    public static void main(String[] files) throws Exception {
        var lifetime = Disposer.newDisposable();
        try {
            var config = new CompilerConfiguration();
            org.jetbrains.kotlin.cli.FrontendConfigurationKeysKt.setExtensionsStorage(config, new org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar.ExtensionStorage());
            var env = KotlinCoreEnvironment.createForProduction(lifetime, config, EnvironmentConfigFiles.JVM_CONFIG_FILES);
            var factory = new KtPsiFactory(env.getProject(), false);
            for (String path : files) {
                var file = Path.of(path);
                text = Files.readString(file).replace("\r\n","\n");
                var kt = factory.createFile(file.getFileName().toString(), text);
                var error = PsiTreeUtil.findChildOfType(kt, PsiErrorElement.class);
                if (error != null) throw new IllegalArgumentException(path + " " + error.getErrorDescription());
                System.out.println("file\t" + path + "\t" + kt.getPackageFqName().asString());
                for (var d : kt.getDeclarations()) visit(d, "", "公开");
            }
        } finally { Disposer.dispose(lifetime); }
    }

    static void visit(KtDeclaration d, String owner, String access) {
        if (d instanceof KtAnonymousInitializer) return;
        if (d.hasModifier(KtTokens.PRIVATE_KEYWORD)) access = "私有";
        else if (d.hasModifier(KtTokens.INTERNAL_KEYWORD) && !access.equals("私有")) access = "内部";
        else if (d.hasModifier(KtTokens.PROTECTED_KEYWORD) && access.equals("公开")) access = "受保护";
        String name = d.getName(), kind;
        PsiElement body = null;
        if (d instanceof KtEnumEntry) kind = "枚举值";
        else if (d instanceof KtClass c) {
            kind = c.isInterface() ? "接口" : c.isEnum() ? "枚举" : "类";
        } else if (d instanceof KtObjectDeclaration o) {
            kind = "对象";
            if (o.isCompanion() && name == null) name = "Companion";
        } else if (d instanceof KtConstructor<?>) {
            kind = "构造";
            name = "constructor";
        } else if (d instanceof KtNamedFunction f) {
            kind = f.getReceiverTypeReference() == null ? "函数" : "扩展函数";
            body = f.getBodyExpression();
        } else if (d instanceof KtTypeAlias) kind = "类型别名";
        else if (d instanceof KtParameter) kind = "构造属性";
        else if (d instanceof KtProperty p) {
            kind = p.getReceiverTypeReference() == null ? "属性" : "扩展属性";
            if (!p.getAccessors().isEmpty()) body = p.getAccessors().get(0);
        } else throw new IllegalArgumentException("未支持的声明 " + d.getClass());
        if (name == null) throw new IllegalArgumentException(d.getText().substring(0, Math.min(100,d.getTextLength())));
        if (d instanceof KtClassOrObject c) body = c.getBody();
        int start = d.getTextRange().getStartOffset(), end = d.getTextRange().getEndOffset();
        int cut = body == null ? end : body.getTextRange().getStartOffset();
        var doc = d.getDocComment();
        int sig = doc == null ? start : doc.getTextRange().getEndOffset();
        String signature = text.substring(sig,cut).strip().replaceFirst("\\s*=\\s*$","");
        if (d instanceof KtProperty p && p.getInitializer()!=null && signature.length()>180)
            signature = text.substring(sig,p.getInitializer().getTextRange().getStartOffset()).strip()+" …";
        if (d instanceof KtPrimaryConstructor && signature.startsWith("(")) signature = "constructor"+signature;
        String full = owner.isEmpty() ? name : owner+"."+name;
        System.out.println(String.join("\t",access,kind,full,Integer.toString(start),Integer.toString(end),
            encode(signature),encode(doc==null ? "" : doc.getText())));
        if (d instanceof KtClassOrObject c) {
            if (c.getPrimaryConstructor()!=null) visit(c.getPrimaryConstructor(),full,access);
            for (var p : c.getPrimaryConstructorParameters()) if (p.hasValOrVar()) visit(p,full,access);
            for (var member : c.getDeclarations()) visit(member,full,access);
        }
    }
}
