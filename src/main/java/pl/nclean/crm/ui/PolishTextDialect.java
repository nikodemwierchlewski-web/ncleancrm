package pl.nclean.crm.ui;

import java.util.Set;

import org.springframework.stereotype.Component;
import org.thymeleaf.context.IExpressionContext;
import org.thymeleaf.dialect.AbstractDialect;
import org.thymeleaf.dialect.IExpressionObjectDialect;
import org.thymeleaf.expression.IExpressionObjectFactory;

@Component
public class PolishTextDialect extends AbstractDialect implements IExpressionObjectDialect {
    private static final PolishText TEXT=new PolishText();

    public PolishTextDialect(){super("ncLEAN");}

    @Override public IExpressionObjectFactory getExpressionObjectFactory(){
        return new IExpressionObjectFactory(){
            @Override public Set<String> getAllExpressionObjectNames(){return Set.of("pl");}
            @Override public Object buildObject(IExpressionContext context,String name){return "pl".equals(name) ? TEXT : null;}
            @Override public boolean isCacheable(String name){return true;}
        };
    }
}
