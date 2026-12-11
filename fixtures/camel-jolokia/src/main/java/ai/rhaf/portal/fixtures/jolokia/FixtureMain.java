package ai.rhaf.portal.fixtures.jolokia;

import org.apache.camel.main.Main;

public final class FixtureMain {

    public static void main(String[] args) throws Exception {
        Main camel = new Main();
        camel.configure().addRoutesBuilder(MyRouter.class);
        camel.run(args);
    }
}
