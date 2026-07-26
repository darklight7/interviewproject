package com.example.notif.template;

import java.util.LinkedHashMap;
import java.util.Map;

import com.example.notif.common.Channel;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TemplateRendererTest {

    private final TemplateRenderer renderer = new TemplateRenderer();

    @Test
    void substitutesPlaceholders() {
        String out = renderer.render("Hello {{name}}, welcome to {{company}}!",
                Map.of("name", "Sid", "company", "Acme"), Channel.SMS);

        assertThat(out).isEqualTo("Hello Sid, welcome to Acme!");
    }

    @Test
    void toleratesWhitespaceInsideBraces() {
        assertThat(renderer.render("Hi {{ name }}", Map.of("name", "Sid"), Channel.SMS))
                .isEqualTo("Hi Sid");
    }

    @Test
    void repeatedPlaceholderIsSubstitutedEveryTime() {
        assertThat(renderer.render("{{a}}-{{a}}-{{a}}", Map.of("a", "x"), Channel.SMS))
                .isEqualTo("x-x-x");
    }

    @Test
    void reportsEveryMissingVariableAtOnce() {
        assertThatThrownBy(() -> renderer.render(
                "{{first}} {{second}} {{third}}", Map.of("second", "ok"), Channel.SMS))
                .isInstanceOf(TemplateVariableException.class)
                .satisfies(ex -> assertThat(((TemplateVariableException) ex).getMissingVariables())
                        .containsExactly("first", "third"));
    }

    @Test
    void missingVariableIsAnErrorRatherThanAnEmptyString() {
        // Rendering an empty string would ship a broken message to a real customer.
        assertThatThrownBy(() -> renderer.render("Hello {{name}}", Map.of(), Channel.SMS))
                .isInstanceOf(TemplateVariableException.class);
    }

    @Test
    void nullVariableMapIsTreatedAsNoVariables() {
        assertThat(renderer.render("static text", null, Channel.SMS)).isEqualTo("static text");
        assertThatThrownBy(() -> renderer.render("{{x}}", null, Channel.SMS))
                .isInstanceOf(TemplateVariableException.class);
    }

    @Test
    void escapesHtmlForEmailOnly() {
        Map<String, String> vars = Map.of("name", "<script>alert('x')</script>");

        assertThat(renderer.render("Hi {{name}}", vars, Channel.EMAIL))
                .isEqualTo("Hi &lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;");

        // SMS and push are plain text; escaping there would corrupt the message.
        assertThat(renderer.render("Hi {{name}}", vars, Channel.SMS))
                .isEqualTo("Hi <script>alert('x')</script>");
    }

    @Test
    void escapesAmpersandsAndQuotesForEmail() {
        assertThat(renderer.render("{{v}}", Map.of("v", "Tom & \"Jerry\""), Channel.EMAIL))
                .isEqualTo("Tom &amp; &quot;Jerry&quot;");
    }

    @Test
    void doubledBracesEscapeALiteralPlaceholder() {
        assertThat(renderer.render("{{{{name}} is literal", Map.of(), Channel.SMS))
                .isEqualTo("{{name}} is literal");
    }

    @Test
    void unterminatedPlaceholderIsRejected() {
        assertThatThrownBy(() -> renderer.render("Hello {{name", Map.of("name", "x"), Channel.SMS))
                .isInstanceOf(TemplateVariableException.class)
                .hasMessageContaining("Unterminated");
    }

    @Test
    void malformedPlaceholderNameIsRejected() {
        assertThatThrownBy(() -> renderer.render("{{not a name}}", Map.of(), Channel.SMS))
                .isInstanceOf(TemplateVariableException.class)
                .hasMessageContaining("Invalid placeholder name");

        assertThatThrownBy(() -> renderer.render("{{9lives}}", Map.of(), Channel.SMS))
                .isInstanceOf(TemplateVariableException.class);
    }

    @Test
    void dottedNamesAreValidAndTreatedAsFlatKeys() {
        assertThat(renderer.render("{{user.name}}", Map.of("user.name", "Sid"), Channel.SMS))
                .isEqualTo("Sid");
    }

    @Test
    void handlesNullAndEmptyTemplates() {
        assertThat(renderer.render(null, Map.of(), Channel.SMS)).isEmpty();
        assertThat(renderer.render("", Map.of(), Channel.SMS)).isEmpty();
    }

    @Test
    void extractVariablesReturnsFirstAppearanceOrderWithoutDuplicates() {
        assertThat(renderer.extractVariables("{{b}} {{a}} {{b}} plain {{c}}"))
                .containsExactly("b", "a", "c");
    }

    @Test
    void extractVariablesSkipsEscapedLiterals() {
        assertThat(renderer.extractVariables("{{{{notAVariable}} but {{real}}"))
                .containsExactly("real");
    }

    @Test
    void extractVariablesOnTemplateWithoutPlaceholders() {
        assertThat(renderer.extractVariables("no placeholders here")).isEmpty();
        assertThat(renderer.extractVariables(null)).isEmpty();
    }

    @Test
    void substitutedValueContainingBracesIsNotRecursivelyRendered() {
        // A value that looks like a placeholder must not be expanded — that would let a caller-supplied
        // value reach into the variable map.
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("a", "{{b}}");
        vars.put("b", "secret");

        assertThat(renderer.render("{{a}}", vars, Channel.SMS)).isEqualTo("{{b}}");
    }
}
