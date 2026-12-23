package org.jobsite.buildingblocks.domain;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Outcome of an operation that can fail in an expected way (Foundations §3.3, §5.3): either a
 * {@link Success} with a value or a {@link Failure} with an {@link Error}. Exceptions are for bugs
 * and infrastructure faults only.
 *
 * <ul>
 *   <li>K-21: the wrong accessor throws {@link IllegalStateException}; {@code failure(null)} throws
 *       {@link NullPointerException}.
 *   <li>K-22: {@code map}, {@code flatMap}, {@code ensure} apply only on success.
 *   <li>K-23: {@code fold}, {@code onSuccess}, {@code onFailure} run exactly the matching branch.
 *   <li>K-24: {@link #firstFailure(Result[])} returns the first failure in argument order.
 *   <li>K-25: value equality (records).
 * </ul>
 *
 * @param <T> type of the success value ({@code Void} for "no value")
 */
public sealed interface Result<T> permits Result.Success, Result.Failure {

  /**
   * A successful result.
   *
   * @param value the value; may be {@code null} only for {@code Result<Void>}
   * @param <T> value type
   */
  record Success<T>(T value) implements Result<T> {

    @Override
    public boolean isSuccess() {
      return true;
    }

    @Override
    public Error error() {
      throw new IllegalStateException("error() called on a Success");
    }

    @Override
    public <U> Result<U> map(Function<? super T, ? extends U> f) {
      Objects.requireNonNull(f, "f");
      return new Success<>(f.apply(value));
    }

    @Override
    public <U> Result<U> flatMap(Function<? super T, Result<U>> f) {
      Objects.requireNonNull(f, "f");
      return Objects.requireNonNull(f.apply(value), "flatMap function returned null");
    }

    @Override
    public Result<T> ensure(Predicate<? super T> condition, Error ifFalse) {
      Objects.requireNonNull(condition, "condition");
      Objects.requireNonNull(ifFalse, "ifFalse");
      return condition.test(value) ? this : new Failure<>(ifFalse);
    }

    @Override
    public <R> R fold(
        Function<? super T, ? extends R> onSuccess, Function<Error, ? extends R> onFailure) {
      Objects.requireNonNull(onSuccess, "onSuccess");
      Objects.requireNonNull(onFailure, "onFailure");
      return onSuccess.apply(value);
    }

    @Override
    public Result<T> onSuccess(Consumer<? super T> action) {
      Objects.requireNonNull(action, "action");
      action.accept(value);
      return this;
    }

    @Override
    public Result<T> onFailure(Consumer<Error> action) {
      Objects.requireNonNull(action, "action");
      return this;
    }
  }

  /**
   * A failed result.
   *
   * @param error the error; never {@code null}
   * @param <T> value type the operation would have returned
   */
  record Failure<T>(Error error) implements Result<T> {

    /** Rejects a {@code null} error (K-21). */
    public Failure {
      Objects.requireNonNull(error, "error");
    }

    @Override
    public boolean isSuccess() {
      return false;
    }

    @Override
    public T value() {
      throw new IllegalStateException("value() called on a Failure (" + error.code() + ")");
    }

    @Override
    public <U> Result<U> map(Function<? super T, ? extends U> f) {
      Objects.requireNonNull(f, "f");
      return new Failure<>(error);
    }

    @Override
    public <U> Result<U> flatMap(Function<? super T, Result<U>> f) {
      Objects.requireNonNull(f, "f");
      return new Failure<>(error);
    }

    @Override
    public Result<T> ensure(Predicate<? super T> condition, Error ifFalse) {
      Objects.requireNonNull(condition, "condition");
      Objects.requireNonNull(ifFalse, "ifFalse");
      return this;
    }

    @Override
    public <R> R fold(
        Function<? super T, ? extends R> onSuccess, Function<Error, ? extends R> onFailure) {
      Objects.requireNonNull(onSuccess, "onSuccess");
      Objects.requireNonNull(onFailure, "onFailure");
      return onFailure.apply(error);
    }

    @Override
    public Result<T> onSuccess(Consumer<? super T> action) {
      Objects.requireNonNull(action, "action");
      return this;
    }

    @Override
    public Result<T> onFailure(Consumer<Error> action) {
      Objects.requireNonNull(action, "action");
      action.accept(error);
      return this;
    }
  }

  /** A success holding {@code value}. */
  static <T> Result<T> success(T value) {
    return new Success<>(value);
  }

  /** A {@code Result<Void>} success (value {@code null}). */
  static Result<Void> success() {
    return new Success<>(null);
  }

  /**
   * A failure holding {@code error}.
   *
   * @throws NullPointerException if {@code error} is {@code null}
   */
  static <T> Result<T> failure(Error error) {
    return new Failure<>(error);
  }

  /** The first failure in argument order, or {@link #success()} if none failed (K-24). */
  static Result<Void> firstFailure(Result<?>... results) {
    for (Result<?> r : results) {
      if (r.isFailure()) {
        return new Failure<>(r.error());
      }
    }
    return success();
  }

  /** {@code true} for a {@link Success}. */
  boolean isSuccess();

  /** {@code true} for a {@link Failure}. */
  default boolean isFailure() {
    return !isSuccess();
  }

  /**
   * The success value.
   *
   * @throws IllegalStateException on a failure
   */
  T value();

  /**
   * The failure's error.
   *
   * @throws IllegalStateException on a success
   */
  Error error();

  /** Applies {@code f} to the value of a success; a failure passes through unchanged. */
  <U> Result<U> map(Function<? super T, ? extends U> f);

  /** Applies {@code f} to the value of a success; a failure passes through unchanged. */
  <U> Result<U> flatMap(Function<? super T, Result<U>> f);

  /** Turns a success whose value fails {@code condition} into {@code failure(ifFalse)}. */
  Result<T> ensure(Predicate<? super T> condition, Error ifFalse);

  /** Applies exactly one of the two functions. */
  <R> R fold(Function<? super T, ? extends R> onSuccess, Function<Error, ? extends R> onFailure);

  /** Runs {@code action} with the value of a success; returns this result. */
  Result<T> onSuccess(Consumer<? super T> action);

  /** Runs {@code action} with the error of a failure; returns this result. */
  Result<T> onFailure(Consumer<Error> action);
}
