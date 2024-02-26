#pragma once

#include <ostream>
#include <vector>

template <typename A, typename B>
std::ostream &operator<<(std::ostream &os, const std::pair<A, B> &v) {
  os << "(" << v.first << ", " << v.second << ")";
  return os;
}

template <typename T>
std::ostream &operator<<(std::ostream &os, const std::vector<T> &v) {
  os << "[";
  if (auto i = v.begin(), e = v.end(); i != e) {
    os << *i++;
    for (; i != e; ++i) os << ", " << *i;
  }
  os << "]";

  return os;
}

#include <gtest/gtest.h>

#include <ApprovalTests/ApprovalTests.hpp>
