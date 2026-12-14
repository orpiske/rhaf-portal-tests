package ai.rhaf.portal.fixtures.jolokia;

import org.apache.camel.builder.RouteBuilder;

public class MyRouter extends RouteBuilder {

    @Override
    public void configure() {
        from("timer:hello?period={{timer.period}}").routeId("hello")
            .setBody(constant("{{greeting}}"))
            .to("log:foo");
    }

}
