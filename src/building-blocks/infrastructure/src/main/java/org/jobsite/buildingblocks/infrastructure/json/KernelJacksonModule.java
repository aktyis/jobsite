package org.jobsite.buildingblocks.infrastructure.json;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationConfig;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.deser.Deserializers;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.BeanSerializerModifier;
import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.RecordComponent;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Identifier;

/**
 * Wire format of kernel identities (Foundations §3.6, §5.8, G-XQ-44): every single-component {@link
 * Identifier} record ({@code record JobSeekerId(UUID value)}, {@code record SkillCode(String
 * value)}) is written as its plain value (UUID string or string) and read back through its
 * canonical constructor, so its validation runs.
 *
 * <p>Registered with Spring Boot's {@code ObjectMapper} (REST) and with the event serializer.
 */
public final class KernelJacksonModule extends SimpleModule {

  private static final long serialVersionUID = 1L;

  /** Creates the module. */
  public KernelJacksonModule() {
    super("jobsite-kernel");
    setSerializerModifier(new IdentifierSerializers());
  }

  @Override
  public void setupModule(SetupContext context) {
    super.setupModule(context);
    context.addDeserializers(new IdentifierDeserializers());
  }

  /** The single component of an identifier record with a UUID or String value, or null. */
  static RecordComponent valueComponent(Class<?> type) {
    if (!type.isRecord() || !Identifier.class.isAssignableFrom(type)) {
      return null;
    }
    RecordComponent[] components = type.getRecordComponents();
    if (components.length != 1) {
      return null;
    }
    Class<?> valueType = components[0].getType();
    return valueType == UUID.class || valueType == String.class ? components[0] : null;
  }

  private static final class IdentifierSerializers extends BeanSerializerModifier {
    private static final long serialVersionUID = 1L;

    @Override
    public JsonSerializer<?> modifySerializer(
        SerializationConfig config, BeanDescription description, JsonSerializer<?> serializer) {
      RecordComponent component = valueComponent(description.getBeanClass());
      return component == null ? serializer : new ValueSerializer(component);
    }
  }

  private static final class IdentifierDeserializers extends Deserializers.Base {
    private static final long serialVersionUID = 1L;

    @Override
    public JsonDeserializer<?> findBeanDeserializer(
        JavaType type, DeserializationConfig config, BeanDescription description) {
      RecordComponent component = valueComponent(type.getRawClass());
      return component == null ? null : new ValueDeserializer(type.getRawClass(), component);
    }
  }

  private static final class ValueSerializer extends JsonSerializer<Object> {
    private final MethodHandle accessor;

    ValueSerializer(RecordComponent component) {
      try {
        this.accessor = MethodHandles.publicLookup().unreflect(component.getAccessor());
      } catch (IllegalAccessException e) {
        throw new IllegalStateException("cannot access " + component, e);
      }
    }

    @Override
    public void serialize(Object id, JsonGenerator generator, SerializerProvider provider)
        throws IOException {
      Object value;
      try {
        value = accessor.invoke(id);
      } catch (Throwable t) {
        throw new IOException("cannot read identifier " + id.getClass().getName(), t);
      }
      generator.writeString(value.toString());
    }
  }

  private static final class ValueDeserializer extends JsonDeserializer<Object> {
    private final Class<?> type;
    private final boolean uuid;
    private final MethodHandle constructor;

    ValueDeserializer(Class<?> type, RecordComponent component) {
      this.type = type;
      this.uuid = component.getType() == UUID.class;
      try {
        this.constructor =
            MethodHandles.publicLookup()
                .findConstructor(type, MethodType.methodType(void.class, component.getType()));
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException("no canonical constructor on " + type.getName(), e);
      }
    }

    @Override
    public Object deserialize(JsonParser parser, DeserializationContext context)
        throws IOException {
      if (parser.currentToken() != JsonToken.VALUE_STRING) {
        return context.handleUnexpectedToken(type, parser);
      }
      String text = parser.getText();
      try {
        return constructor.invoke(uuid ? UUID.fromString(text) : text);
      } catch (IllegalArgumentException e) {
        return context.handleWeirdStringValue(type, text, e.getMessage());
      } catch (Throwable t) {
        throw new IOException("cannot create " + type.getName() + " from '" + text + "'", t);
      }
    }
  }
}
